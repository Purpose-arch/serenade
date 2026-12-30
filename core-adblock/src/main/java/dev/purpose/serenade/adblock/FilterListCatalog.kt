package dev.purpose.serenade.adblock

/**
 * Curated regional, annoyance, and category filter subscriptions.
 * Custom user lists are always marked `trusted = false` so they cannot inject scriptlets.
 */
data class FilterSubscription(
    val id: String,
    val name: String,
    val url: String,
    val category: String,
    val trusted: Boolean = true,
    val enabledByDefault: Boolean = false,
)

object FilterListCatalog {
    val subscriptions: List<FilterSubscription> = listOf(
        FilterSubscription(
            id = "easylist_cookie",
            name = "EasyList Cookie Notices",
            url = "https://secure.fanboy.co.nz/fanboy-cookiemonster.txt",
            category = "annoyances",
        ),
        FilterSubscription(
            id = "fanboy_annoyances",
            name = "Fanboy Annoyances",
            url = "https://easylist.to/easylist/fanboy-annoyance.txt",
            category = "annoyances",
        ),
        FilterSubscription(
            id = "ru_adlist",
            name = "RU AdList",
            url = "https://easylist-downloads.adblockplus.org/ruadlist+easylist.txt",
            category = "regional",
        ),
        FilterSubscription(
            id = "hagezi_malware",
            name = "HaGeZi Threat Intelligence",
            url = "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/tif.txt",
            category = "security",
        ),
        FilterSubscription(
            id = "hagezi_gambling",
            name = "HaGeZi Gambling",
            url = "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/gambling.txt",
            category = "category",
        ),
        FilterSubscription(
            id = "hagezi_nsfw",
            name = "HaGeZi NSFW",
            url = "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/nsfw.txt",
            category = "category",
        ),
        FilterSubscription(
            id = "hagezi_fake",
            name = "HaGeZi Fake & Scam",
            url = "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/fake.txt",
            category = "security",
        ),
    )
}
