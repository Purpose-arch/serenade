use std::env;
use std::fs;
use std::io::Write;
use std::path::Path;
use std::process;

use adblock::lists::{FilterSet, ParseOptions};
use adblock::resources::Resource;
use adblock::Engine;

fn main() {
    let args: Vec<String> = env::args().collect();
    if args.len() != 3 && args.len() != 4 {
        eprintln!("Usage: build_snapshot <lists_dir> <out_engine_dat> [resources_json]");
        process::exit(1);
    }

    let lists_dir = Path::new(&args[1]);
    let out_path = Path::new(&args[2]);
    let resources_path = args.get(3).map(Path::new);

    let mut entries: Vec<_> = match fs::read_dir(lists_dir) {
        Ok(rd) => rd
            .filter_map(|e| e.ok())
            .map(|e| e.path())
            .filter(|p| p.extension().and_then(|s| s.to_str()) == Some("txt"))
            .collect(),
        Err(err) => {
            eprintln!("ERROR: cannot read lists_dir {}: {err}", lists_dir.display());
            process::exit(1);
        }
    };
    entries.sort();

    if entries.is_empty() {
        eprintln!("ERROR: no .txt filter lists found in {}", lists_dir.display());
        process::exit(1);
    }

    let mut filter_set = FilterSet::new(false);
    let parse_opts = ParseOptions::default();
    let mut total_lists = 0usize;
    let mut total_lines = 0usize;

    for path in &entries {
        let content = match fs::read_to_string(path) {
            Ok(c) => c,
            Err(err) => {
                eprintln!("ERROR: failed reading {}: {err}", path.display());
                process::exit(1);
            }
        };
        if content.trim().is_empty() {
            eprintln!("ERROR: empty filter list {}", path.display());
            process::exit(1);
        }
        let rules = content
            .lines()
            .filter(|l| {
                let t = l.trim();
                !t.is_empty() && !t.starts_with('!') && !t.starts_with('[')
            })
            .count();
        total_lines += rules;
        total_lists += 1;
        filter_set.add_filter_list(content, parse_opts);
        println!(
            "  loaded {} ({} rules)",
            path.file_name().unwrap_or_default().to_string_lossy(),
            rules
        );
    }

    let mut engine = Engine::new_with_filter_set(filter_set);

    let mut loaded_resources = 0usize;
    if let Some(res_path) = resources_path {
        let res_json = match fs::read_to_string(res_path) {
            Ok(s) => s,
            Err(err) => {
                eprintln!("ERROR: failed reading resources_json {}: {err}", res_path.display());
                process::exit(1);
            }
        };
        let resources: Vec<Resource> = match serde_json::from_str(&res_json) {
            Ok(r) => r,
            Err(err) => {
                eprintln!("ERROR: failed parsing resources_json {}: {err}", res_path.display());
                process::exit(1);
            }
        };
        if resources.is_empty() {
            eprintln!("ERROR: resources_json {} contains 0 resources", res_path.display());
            process::exit(1);
        }
        loaded_resources = resources.len();
        engine.use_resources(resources);
        println!("  validated {} resources from {}", loaded_resources, res_path.display());
    }

    let bytes = engine.serialize();
    if bytes.len() < 512 * 1024 {
        eprintln!(
            "ERROR: serialized engine.dat is too small ({} bytes); refusing to bundle",
            bytes.len()
        );
        process::exit(1);
    }

    if let Some(parent) = out_path.parent() {
        if let Err(err) = fs::create_dir_all(parent) {
            eprintln!("ERROR: cannot create output dir {}: {err}", parent.display());
            process::exit(1);
        }
    }

    let tmp_path = out_path.with_extension("dat.tmp");
    let write_res = (|| -> std::io::Result<()> {
        let mut f = fs::File::create(&tmp_path)?;
        f.write_all(&bytes)?;
        f.sync_all()?;
        Ok(())
    })();
    if let Err(err) = write_res {
        let _ = fs::remove_file(&tmp_path);
        eprintln!("ERROR: failed writing {}: {err}", tmp_path.display());
        process::exit(1);
    }
    if let Err(err) = fs::rename(&tmp_path, out_path) {
        let _ = fs::remove_file(&tmp_path);
        eprintln!("ERROR: failed renaming {} -> {}: {err}", tmp_path.display(), out_path.display());
        process::exit(1);
    }

    println!(
        "OK: compiled {} lists ({} rules, {} resources) -> {} ({} bytes)",
        total_lists,
        total_lines,
        loaded_resources,
        out_path.display(),
        bytes.len()
    );
}
