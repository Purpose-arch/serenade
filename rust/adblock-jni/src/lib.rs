mod list_preparser;

use std::fs;
use std::io::Write;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::Path;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Arc;

use adblock::lists::{FilterSet, ParseOptions};
use adblock::request::Request;
use adblock::resources::Resource;
use adblock::Engine;
use arc_swap::ArcSwap;
use jni::objects::{JClass, JObjectArray, JString};
use jni::sys::{jboolean, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use once_cell::sync::Lazy;
use serde::Serialize;

static ENGINE: Lazy<ArcSwap<Option<Engine>>> = Lazy::new(|| ArcSwap::from_pointee(None));
static BLOCKED_COUNT: AtomicU64 = AtomicU64::new(0);
static CHECKED_COUNT: AtomicU64 = AtomicU64::new(0);

#[derive(Serialize)]
struct CosmeticPayload {
    hide_selectors: Vec<String>,
    injected_script: String,
    generichide: bool,
}

#[derive(Serialize)]
struct EngineStats {
    loaded: bool,
    checked: u64,
    blocked: u64,
}

/// Prevents Rust panics from unwinding across the JNI FFI boundary and crashing the JVM.
fn guard<T>(fallback: T, f: impl FnOnce() -> T) -> T {
    catch_unwind(AssertUnwindSafe(f)).unwrap_or(fallback)
}

/// Wraps uBO scriptlets in a shared `scriptletGlobals` closure so multiple scriptlets
/// on the same page can coordinate state without polluting `window`.
fn wrap_scriptlet_script(script: String) -> String {
    if script.trim().is_empty() {
        return String::new();
    }
    format!("(function(){{\nconst scriptletGlobals = {{}};\n{script}\n}})();")
}

fn read_jstring(env: &mut JNIEnv, input: &JString) -> Option<String> {
    if input.is_null() {
        return None;
    }
    env.get_string(input).ok().map(|s| s.into())
}

fn to_jstring(env: &mut JNIEnv, value: &str) -> jstring {
    env.new_string(value)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn apply_resources(engine: &mut Engine, resources_json: &str) -> usize {
    if resources_json.trim().is_empty() {
        return 0;
    }
    match serde_json::from_str::<Vec<Resource>>(resources_json) {
        Ok(resources) => {
            let count = resources.len();
            engine.use_resources(resources);
            count
        }
        Err(_) => 0,
    }
}

fn build_engine_from_snapshot(path: &Path, resources_json: Option<&str>) -> Option<Engine> {
    let bytes = fs::read(path).ok()?;
    if bytes.is_empty() {
        return None;
    }
    let mut engine = Engine::new_with_filter_set(FilterSet::new(false));
    if engine.deserialize(&bytes).is_err() {
        return None;
    }
    // adblock-rust does not include ResourceStorage in serialized engine.dat,
    // so always re-attach resources.json when restoring from snapshot.
    if let Some(json_str) = resources_json {
        apply_resources(&mut engine, json_str);
    }
    Some(engine)
}

#[no_mangle]
pub extern "system" fn Java_dev_purpose_serenade_adblock_AdblockNativeBridge_nativeInitFromSnapshot(
    mut env: JNIEnv,
    _class: JClass,
    snapshot_path: JString,
    resources_json: JString,
) -> jboolean {
    guard(JNI_FALSE, || {
        let Some(path_str) = read_jstring(&mut env, &snapshot_path) else {
            return JNI_FALSE;
        };
        let res_opt = read_jstring(&mut env, &resources_json);
        let path = Path::new(&path_str);
        match build_engine_from_snapshot(path, res_opt.as_deref()) {
            Some(engine) => {
                ENGINE.store(Arc::new(Some(engine)));
                JNI_TRUE
            }
            None => JNI_FALSE,
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_dev_purpose_serenade_adblock_AdblockNativeBridge_nativeCompileAndSave(
    mut env: JNIEnv,
    _class: JClass,
    raw_lists: JObjectArray,
    resources_json: JString,
    out_path: JString,
) -> jboolean {
    guard(JNI_FALSE, || {
        let Some(out_path_str) = read_jstring(&mut env, &out_path) else {
            return JNI_FALSE;
        };

        let mut filter_set = FilterSet::new(false);
        let parse_opts = ParseOptions::default();

        let count = env.get_array_length(&raw_lists).unwrap_or(0);
        for idx in 0..count {
            let Ok(elem) = env.get_object_array_element(&raw_lists, idx) else {
                continue;
            };
            let jstr = JString::from(elem);
            if let Some(content) = read_jstring(&mut env, &jstr) {
                let prepared = list_preparser::prepare(&content);
                if prepared.rule_lines > 0 {
                    filter_set.add_filter_list(prepared.text, parse_opts);
                }
            }
        }

        let mut engine = Engine::new_with_filter_set(filter_set);

        if let Some(json_str) = read_jstring(&mut env, &resources_json) {
            apply_resources(&mut engine, &json_str);
        }

        let bytes = engine.serialize();
        if bytes.is_empty() {
            return JNI_FALSE;
        }

        let target = Path::new(&out_path_str);
        if let Some(parent) = target.parent() {
            let _ = fs::create_dir_all(parent);
        }
        let tmp_path = format!("{out_path_str}.tmp");
        let write_ok = (|| -> std::io::Result<()> {
            let mut file = fs::File::create(&tmp_path)?;
            file.write_all(&bytes)?;
            file.sync_all()?;
            Ok(())
        })();
        if write_ok.is_err() {
            let _ = fs::remove_file(&tmp_path);
            return JNI_FALSE;
        }
        if fs::rename(&tmp_path, target).is_err() {
            let _ = fs::remove_file(&tmp_path);
            return JNI_FALSE;
        }

        ENGINE.store(Arc::new(Some(engine)));
        JNI_TRUE
    })
}

fn evaluate_network_block(
    env: &mut JNIEnv,
    url: &JString,
    source_url: &JString,
    request_type: &JString,
    method: &str,
) -> jstring {
    let guard_ref = ENGINE.load();
    let Some(engine) = guard_ref.as_ref() else {
        return std::ptr::null_mut();
    };
    CHECKED_COUNT.fetch_add(1, Ordering::Relaxed);

    let Some(url_str) = read_jstring(env, url) else {
        return std::ptr::null_mut();
    };
    let source_str = read_jstring(env, source_url).unwrap_or_default();
    let type_str = read_jstring(env, request_type).unwrap_or_else(|| "other".to_string());
    let normalized_method = match method.trim().to_ascii_uppercase().as_str() {
        "GET" | "HEAD" | "POST" => method.trim().to_ascii_uppercase(),
        _ => "GET".to_string(),
    };

    let Ok(request) = Request::new(&url_str, &source_str, &type_str, &normalized_method) else {
        return std::ptr::null_mut();
    };

    let result = engine.check_network_request(&request);
    let is_blocked = result.filter.is_some() && (result.exception.is_none() || result.important);
    if is_blocked {
        BLOCKED_COUNT.fetch_add(1, Ordering::Relaxed);
        if let Some(redirect) = result.redirect {
            return to_jstring(env, &redirect);
        }
        return to_jstring(env, "__BLOCK__");
    }
    std::ptr::null_mut()
}

#[no_mangle]
pub extern "system" fn Java_dev_purpose_serenade_adblock_AdblockNativeBridge_nativeShouldBlock(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
    source_url: JString,
    request_type: JString,
) -> jstring {
    guard(std::ptr::null_mut(), || {
        evaluate_network_block(&mut env, &url, &source_url, &request_type, "GET")
    })
}

#[no_mangle]
pub extern "system" fn Java_dev_purpose_serenade_adblock_AdblockNativeBridge_nativeShouldBlockWithMethod(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
    source_url: JString,
    request_type: JString,
    method: JString,
) -> jstring {
    guard(std::ptr::null_mut(), || {
        let method_str = read_jstring(&mut env, &method).unwrap_or_else(|| "GET".to_string());
        evaluate_network_block(&mut env, &url, &source_url, &request_type, &method_str)
    })
}

#[no_mangle]
pub extern "system" fn Java_dev_purpose_serenade_adblock_AdblockNativeBridge_nativeCosmeticResources(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
) -> jstring {
    guard(std::ptr::null_mut(), || {
        let guard_ref = ENGINE.load();
        let Some(engine) = guard_ref.as_ref() else {
            return std::ptr::null_mut();
        };
        let Some(url_str) = read_jstring(&mut env, &url) else {
            return std::ptr::null_mut();
        };

        let resources = engine.url_cosmetic_resources(&url_str);
        let payload = CosmeticPayload {
            hide_selectors: resources.hide_selectors.into_iter().collect(),
            injected_script: wrap_scriptlet_script(resources.injected_script),
            generichide: resources.generichide,
        };

        match serde_json::to_string(&payload) {
            Ok(json) => to_jstring(&mut env, &json),
            Err(_) => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_dev_purpose_serenade_adblock_AdblockNativeBridge_nativeEngineStats(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    guard(std::ptr::null_mut(), || {
        let loaded = ENGINE.load().is_some();
        let stats = EngineStats {
            loaded,
            checked: CHECKED_COUNT.load(Ordering::Relaxed),
            blocked: BLOCKED_COUNT.load(Ordering::Relaxed),
        };
        match serde_json::to_string(&stats) {
            Ok(json) => to_jstring(&mut env, &json),
            Err(_) => std::ptr::null_mut(),
        }
    })
}

/// Strips scriptlet/redirect injection directives from untrusted custom filter lists
/// (`PermissionMask` pattern from `ClintBrowser/native/quiverguard-jni/src/lib.rs`).
fn strip_untrusted_directives(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    for line in text.lines() {
        let lowered = line.trim().to_ascii_lowercase();
        let compact: String = lowered.chars().filter(|c| !c.is_ascii_whitespace()).collect();
        if compact.contains("##+js(")
            || compact.contains("#@#+js(")
            || compact.contains("redirect=")
            || compact.contains("redirect-rule=")
        {
            continue;
        }
        out.push_str(line);
        out.push('\n');
    }
    out
}

#[no_mangle]
pub extern "system" fn Java_dev_purpose_serenade_adblock_AdblockNativeBridge_nativeCompileAndSaveWithTrust(
    mut env: JNIEnv,
    _class: JClass,
    raw_lists: JObjectArray,
    trusted_flags: jni::objects::JBooleanArray,
    resources_json: JString,
    out_path: JString,
) -> jboolean {
    guard(JNI_FALSE, || {
        let Some(out_path_str) = read_jstring(&mut env, &out_path) else {
            return JNI_FALSE;
        };
        if trusted_flags.is_null() {
            return JNI_FALSE;
        }
        let count = match env.get_array_length(&raw_lists) {
            Ok(len) if len >= 0 => len as usize,
            _ => return JNI_FALSE,
        };
        let flags_count = match env.get_array_length(&trusted_flags) {
            Ok(len) if len >= 0 => len as usize,
            _ => return JNI_FALSE,
        };
        if flags_count != count {
            return JNI_FALSE;
        }
        let mut trust_buf = vec![0u8; count];
        if count > 0 && env.get_boolean_array_region(&trusted_flags, 0, &mut trust_buf).is_err() {
            return JNI_FALSE;
        }

        let mut filter_set = FilterSet::new(false);
        let parse_opts = ParseOptions::default();

        for idx in 0..count {
            let Ok(elem) = env.get_object_array_element(&raw_lists, idx as i32) else {
                continue;
            };
            let jstr = JString::from(elem);
            if let Some(content) = read_jstring(&mut env, &jstr) {
                let prepared = list_preparser::prepare(&content);
                if prepared.rule_lines > 0 {
                    let is_trusted = trust_buf.get(idx).copied().unwrap_or(0) != 0;
                    let text = if is_trusted {
                        prepared.text
                    } else {
                        strip_untrusted_directives(&prepared.text)
                    };
                    filter_set.add_filter_list(text, parse_opts);
                }
            }
        }

        let mut engine = Engine::new_with_filter_set(filter_set);
        if let Some(json_str) = read_jstring(&mut env, &resources_json) {
            apply_resources(&mut engine, &json_str);
        }

        let bytes = engine.serialize();
        if bytes.is_empty() {
            return JNI_FALSE;
        }
        let target = Path::new(&out_path_str);
        if let Some(parent) = target.parent() {
            let _ = fs::create_dir_all(parent);
        }
        let tmp_path = format!("{out_path_str}.tmp");
        let write_ok = (|| -> std::io::Result<()> {
            let mut file = fs::File::create(&tmp_path)?;
            file.write_all(&bytes)?;
            file.sync_all()?;
            Ok(())
        })();
        if write_ok.is_err() || fs::rename(&tmp_path, target).is_err() {
            let _ = fs::remove_file(&tmp_path);
            return JNI_FALSE;
        }
        ENGINE.store(Arc::new(Some(engine)));
        JNI_TRUE
    })
}

#[no_mangle]
pub extern "system" fn Java_dev_purpose_serenade_adblock_AdblockNativeBridge_nativeShouldBlockDebug(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
    source_url: JString,
    request_type: JString,
) -> jstring {
    guard(std::ptr::null_mut(), || {
        let guard_ref = ENGINE.load();
        let Some(engine) = guard_ref.as_ref() else {
            return std::ptr::null_mut();
        };
        let Some(url_str) = read_jstring(&mut env, &url) else {
            return std::ptr::null_mut();
        };
        let source_str = read_jstring(&mut env, &source_url).unwrap_or_default();
        let type_str =
            read_jstring(&mut env, &request_type).unwrap_or_else(|| "other".to_string());
        let Ok(request) = Request::new(&url_str, &source_str, &type_str, "GET") else {
            return std::ptr::null_mut();
        };
        let result = engine.check_network_request(&request);
        let payload = serde_json::json!({
            "blocked": result.filter.is_some() && (result.exception.is_none() || result.important),
            "filter": result.filter,
            "exception": result.exception,
            "important": result.important,
            "redirect": result.redirect,
        });
        match serde_json::to_string(&payload) {
            Ok(json) => to_jstring(&mut env, &json),
            Err(_) => std::ptr::null_mut(),
        }
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn wrap_scriptlet_script_handles_empty_and_non_empty() {
        assert_eq!(wrap_scriptlet_script("   \n ".to_string()), "");
        let wrapped = wrap_scriptlet_script("const x = 1;".to_string());
        assert!(wrapped.starts_with("(function(){"));
        assert!(wrapped.contains("const scriptletGlobals = {};"));
        assert!(wrapped.contains("const x = 1;"));
        assert!(wrapped.ends_with("})();"));
    }

    #[test]
    fn strip_untrusted_directives_removes_scriptlets_and_redirects() {
        let input = "\
||ads.example^$script
example.org##+js(abort-on-property-read, foo)
example.org#@#+js(set-constant, bar, 1)
||tracker.example^$redirect=noopjs
||other.example^$redirect-rule=noop.txt
||safe.example^$image
";
        let out = strip_untrusted_directives(input);
        assert!(out.contains("||ads.example^$script"));
        assert!(out.contains("||safe.example^$image"));
        assert!(!out.contains("##+js("));
        assert!(!out.contains("#@#+js("));
        assert!(!out.contains("redirect="));
        assert!(!out.contains("redirect-rule="));
    }
}
