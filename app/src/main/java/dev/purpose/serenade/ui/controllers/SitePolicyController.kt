package dev.purpose.serenade.ui.controllers

import dev.purpose.serenade.data.db.SitePreferenceEntity
import dev.purpose.serenade.data.policy.CookieMode
import dev.purpose.serenade.data.policy.CookiesControlStore
import dev.purpose.serenade.data.policy.SitePolicy
import dev.purpose.serenade.data.repository.BrowserRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Isolated controller for per-host policies, user element-hiding rules (`user_element_rules`),
 * temporary site relaxation ("site broken?"), and granular cookie overrides.
 */
class SitePolicyController(
    private val repository: BrowserRepository,
    private val scope: CoroutineScope,
    private val onToast: (String) -> Unit,
) {
    val cookiesStore = CookiesControlStore()

    private val elementRulesCache = ConcurrentHashMap<String, List<String>>()
    private val policyCache = ConcurrentHashMap<String, SitePolicy>()
    private val temporaryDisabledHosts = ConcurrentHashMap.newKeySet<String>()

    fun preload() {
        scope.launch(Dispatchers.IO) {
            repository.getAllElementRules()
                .groupBy { SitePolicy.normalizeHost(it.host) }
                .forEach { (host, list) ->
                    val loaded = list.map { it.selector }
                    elementRulesCache.compute(host) { _, existing ->
                        if (existing.isNullOrEmpty()) loaded else (existing + loaded).distinct()
                    }
                }
            runCatching { repository.sitePreferences.first() }
                .getOrDefault(emptyList())
                .forEach { entity ->
                    val h = SitePolicy.normalizeHost(entity.host)
                    if (h.isNotEmpty()) {
                        val key = "${SitePolicy.DEFAULT_PROFILE_ID}::$h"
                        policyCache.putIfAbsent(
                            key,
                            SitePolicy(
                                profileId = SitePolicy.DEFAULT_PROFILE_ID,
                                host = h,
                                adblockEnabled = !entity.adblockDisabled,
                                thirdPartyCookiesAllowed = entity.thirdPartyCookiesAllowed,
                                desktopMode = entity.desktopMode,
                            ),
                        )
                    }
                }
        }
    }

    fun getElementRulesForHostSync(host: String): List<String> =
        elementRulesCache[SitePolicy.normalizeHost(host)].orEmpty()

    fun addElementRule(host: String, selector: String) {
        val h = SitePolicy.normalizeHost(host)
        val s = selector.trim()
        if (h.isEmpty() || s.isEmpty()) return
        elementRulesCache.compute(h) { _, cur ->
            val list = cur.orEmpty()
            if (s in list) list else list + s
        }
        scope.launch(Dispatchers.IO) { repository.addElementRule(h, s) }
        onToast("block hidden for $h")
    }

    fun removeElementRule(host: String, selector: String) {
        val h = SitePolicy.normalizeHost(host)
        val s = selector.trim()
        if (h.isEmpty() || s.isEmpty()) return
        elementRulesCache.computeIfPresent(h) { _, cur ->
            cur.filterNot { it == s }
        }
        scope.launch(Dispatchers.IO) {
            val existing = repository.getElementRulesForHost(h).firstOrNull { it.selector == s }
            if (existing != null) repository.deleteElementRule(existing.id)
        }
    }

    fun clearElementRulesForHost(host: String) {
        val h = SitePolicy.normalizeHost(host)
        if (h.isEmpty()) return
        elementRulesCache.remove(h)
        scope.launch(Dispatchers.IO) { repository.clearElementRulesForHost(h) }
        onToast("cleared rules for $h")
    }

    fun getPolicy(host: String, profileId: String = SitePolicy.DEFAULT_PROFILE_ID): SitePolicy {
        val h = SitePolicy.normalizeHost(host)
        val key = "$profileId::$h"
        val base = policyCache[key] ?: SitePolicy(profileId = profileId, host = h)
        return if (h in temporaryDisabledHosts) {
            base.copy(
                adblockEnabled = false,
                cosmeticFilteringEnabled = false,
                scriptletsEnabled = false,
                thirdPartyCookiesAllowed = true,
            )
        } else {
            base
        }
    }

    fun updatePolicy(policy: SitePolicy) {
        val normalizedHost = SitePolicy.normalizeHost(policy.host)
        val normalized = policy.copy(host = normalizedHost)
        val key = "${normalized.profileId}::$normalizedHost"
        policyCache[key] = normalized
        cookiesStore.setMode(normalizedHost, normalized.cookieMode)
        if (normalizedHost.isNotEmpty() && normalized.profileId == SitePolicy.DEFAULT_PROFILE_ID) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val existing = repository.getSitePreference(normalizedHost)
                    repository.upsertSitePreference(
                        SitePreferenceEntity(
                            host = normalizedHost,
                            darkModeOverride = existing?.darkModeOverride,
                            thirdPartyCookiesAllowed = normalized.thirdPartyCookiesAllowed,
                            desktopMode = normalized.desktopMode,
                            adblockDisabled = !normalized.adblockEnabled,
                        ),
                    )
                }
            }
        }
    }

    fun toggleTemporaryRelaxation(host: String): Boolean {
        val h = SitePolicy.normalizeHost(host)
        if (h.isEmpty()) return false
        val relaxed = if (temporaryDisabledHosts.add(h)) {
            onToast("protection paused for $h")
            true
        } else {
            temporaryDisabledHosts.remove(h)
            onToast("protection restored for $h")
            false
        }
        return relaxed
    }

    fun isTemporarilyRelaxed(host: String): Boolean =
        SitePolicy.normalizeHost(host) in temporaryDisabledHosts

    fun setCookieMode(host: String, mode: CookieMode) {
        cookiesStore.setMode(host, mode)
    }
}
