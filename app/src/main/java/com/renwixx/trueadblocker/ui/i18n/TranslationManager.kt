package com.renwixx.trueadblocker.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class LanguageOption(
	val code: String,
	val nativeName: String,
	val englishName: String,
	val isSystem: Boolean = false,
)

@Immutable
data class MainStrings(
	// Common
	val close: String = "Close",
	val cancel: String = "Cancel",
	val save: String = "Save",
	val apply: String = "Apply",
	val done: String = "Done",
	val optional: String = "Optional",
	val never: String = "Never",
	val btnTest: String = "Test",
	val btnEdit: String = "Edit",
	val btnDelete: String = "Delete",
	val btnStop: String = "Stop",
	val btnStart: String = "Start",
	val btnSearch: String = "Search",
	val btnDefaults: String = "Defaults",
	val clearButton: String = "Clear",
	val rulesButton: String = "Rules",
	val errorPrefix: String = "Error",
	val minShort: String = "m",
	val hrShort: String = "h",
	val appsCountUnit: String = "apps",
	val timeJustNow: String = "just now",
	val timeSecAgo: String = "%ds ago",
	val timeMinAgo: String = "%dm ago",
	val timeHrAgo: String = "%dh ago",
	val timeDayAgo: String = "%dd ago",
	val transportMobile: String = "Mobile",
	val transportDefault: String = "Default",
	val systemDnsLabel: String = "System DNS",
	val cdBack: String = "Back",

	// Navigation tabs
	val navHome: String = "Home",
	val navActivity: String = "Activity",
	val navAnalytics: String = "Analytics",
	val navAdvanced: String = "Advanced",
	val navSettings: String = "Settings",

	// Home
	val statusActive: String = "ACTIVE",
	val statusDeactivated: String = "OFF",
	val statusPaused: String = "PAUSED",
	val statusSnoozed: String = "SNOOZED",
	val statusStandby: String = "STANDBY",
	val menuActivityLogs: String = "Activity Log",
	val menuHttpsSetup: String = "HTTPS Setup",
	val menuEngineConfig: String = "Engine Config",
	val menuSyncBlocklists: String = "Sync Lists",
	val snooze: String = "Snooze",
	val resume: String = "Resume",
	val homeBlockedPrefix: String = "Blocked",
	val homeOutOf: String = "of",
	val homeRequestsSuffix: String = "requests",
	val homeParamsRemoved: String = "trackers stripped",
	val homeDomains: String = "domains",
	val homeRoutes: String = "routes",
	val homeSyncing: String = "Syncing...",
	val homeSnoozedBanner: String = "Snoozed — Tap to resume",
	val homeUpdateAvailable: String = "Update available",
	val homeInstall: String = "Install",
	val homeUpdate: String = "Update",
	val homeHttpsActiveTitle: String = "HTTPS Filtering Active",
	val homeHttpsInstallTitle: String = "Install Root CA",
	val homeHttpsConfigureTitle: String = "Set Up HTTPS Filtering",
	val homeHttpsActiveSub: String = "CA trusted • noop, CSS & WebSocket",
	val homeHttpsInstallSub: String = "CA ready — save & install .crt",
	val homeHttpsConfigureSub: String = "Enable Root CA to filter URL paths",

	// Activity
	val activityTitle: String = "Activity",
	val tabGrouped: String = "GROUPED",
	val tabHttpsUrls: String = "HTTPS URLS",
	val tabLiveRaw: String = "LIVE",
	val filterAll: String = "All",
	val filterBlocked: String = "Blocked",
	val filterAllowed: String = "Allowed",
	val badgeBlocked: String = "BLOCKED",
	val badgeAllowed: String = "ALLOWED",
	val allApps: String = "All Apps",
	val searchPlaceholder: String = "Search...",
	val actLive: String = "Live",
	val actGrouped: String = "Grouped",
	val actAllRequests: String = "All requests",
	val actBlockedOnly: String = "Blocked only",
	val actAllowedOnly: String = "Allowed only",
	val actRecent: String = "Recent",
	val actTopHits: String = "Top",
	val actShortUrls: String = "Short URLs",
	val actByDomain: String = "By Domain",
	val actTypePrefix: String = "Type",
	val actTypeImages: String = "Images",
	val actTypeVideo: String = "Video",
	val actTypeAudio: String = "Audio",
	val actTypeFiles: String = "Files",
	val actTypeFileExt: String = "File / Ext",
	val actTypeDefault: String = "Default",
	val actTypeDefaultFull: String = "Default (HTML / API)",
	val actSearchHint: String = "Domain, URL, or app...",
	val actAllDomains: String = "All domains",
	val actPathsOn: String = "Paths on",
	val actPathsUnit: String = "paths",
	val actEmptyHttps: String = "No HTTPS URLs yet.\nEnable HTTPS filtering with a trusted Root CA.",
	val actEmptyDefault: String = "No matching traffic yet.",
	val actFilterByApp: String = "Filter by App",
	val actSearchAppHint: String = "Search app or package...",
	val actRespTypeTitle: String = "Response Type",
	val actExtLabel: String = "Extension (blank = any)",
	val actExtPlaceholder: String = "apk, pdf, zip, js",

	// Activity Detail Sheet
	val detailActions: String = "Actions",
	val detailAddBlocked: String = "Block (Exact)",
	val detailAddedBlocked: String = "✓ Blocked (Custom)",
	val detailBlockForApps: String = "Block for app(s)...",
	val detailAddAllowed: String = "Allow (Exception)",
	val detailAddedAllowed: String = "✓ Allowed (Custom)",
	val detailEditCustomRule: String = "Custom rule...",
	val detailCopyClipboard: String = "Copy",
	val detailInfo: String = "Details",
	val detailTarget: String = "Target",
	val detailRespType: String = "Type",
	val detailRuleSource: String = "Source",
	val detailMatchedRule: String = "Rule",
	val detailSourceApp: String = "App",
	val detailHits: String = "Hits",
	val detailFirstSeen: String = "First seen",
	val detailLastSeen: String = "Last seen",
	val ruleSourceCustom: String = "Custom Rule",
	val ruleSourceBlocklist: String = "Blocklist",
	val ruleSourceDefault: String = "Default (not in lists)",
	val ruleSourceFirewall: String = "App Firewall",
	val actModifiedOnly: String = "Modified only",
	val badgeModified: String = "Modified",
	val detailInspectElements: String = "Inspect elements & Before/After",
	val inspectorTitle: String = "HTTPS Element Inspector",
	val inspectorTabElements: String = "Elements & Rules",
	val inspectorTabPreview: String = "Before / After",
	val inspectorModeAfter: String = "After",
	val inspectorModeHighlight: String = "Highlight",
	val inspectorModeBefore: String = "Before",
	val inspectorEnableRule: String = "Enable",
	val inspectorDisableSite: String = "Disable on site",
	val inspectorDisableGlobal: String = "Disable globally",
	val inspectorEnableGlobal: String = "Enable globally",
	val inspectorNoSnapshot: String = "No HTML snapshot cached for this URL yet. Reload the page with HTTPS filtering active.",
	val inspectorSiteCosmetic: String = "Cosmetic filtering on this site",
	val inspectorSiteCosmeticSub: String = "Disable if page layout is broken",
	val inspectorSiteGeneric: String = "Generic blocklist selectors",
	val inspectorSiteGenericSub: String = "Disable broad rules, keep site-specific rules",
	val inspectorRemovedParams: String = "Stripped tracking parameters",
	val inspectorAddSelectorHint: String = "Add CSS selector (.banner, #popup)",
	val inspectorSearchHint: String = "Filter selectors...",
	val inspectorEmptySelectors: String = "No matching selectors found for this site yet.",
	val inspectorTagCustom: String = "Custom",
	val inspectorTagSite: String = "Site rule",
	val inspectorTagGeneric: String = "Generic",
	val inspectorElementsUnit: String = "el.",
	val inspectorDisabledGlobal: String = "Off globally",
	val inspectorDisabledSite: String = "Off on site",
	val inspectorSiteTrackParams: String = "Strip tracking parameters on this site",
	val inspectorSiteTrackParamsSub: String = "Disable if URL parameters are required here",
	val inspectorOriginalValue: String = "Original value",
	val inspectorEmptyValue: String = "(empty)",
	val inspectorModePick: String = "Pick",
	val inspectorPickHint: String = "Tap any element on the page to block it",
	val inspectorBlockAll: String = "Block all",
	val inspectorUnblockAll: String = "Unblock all",
	val inspectorPickParent: String = "Parent",
	val inspectorPickPreviewHide: String = "Preview hide",
	val inspectorPickSave: String = "Save rule",
	val inspectorRuleAdded: String = "Selector added",
)

@Immutable
data class ToolsStrings(
	// Analytics & Chart
	val analyticsTitle: String = "Analytics",
	val kpiBlockRatio: String = "Block Rate",
	val kpiTotalRequests: String = "Requests",
	val kpiAllowed: String = "allowed",
	val kpiTrackerParams: String = "Trackers Stripped",
	val kpiTapToEditRules: String = "Edit rules",
	val kpiCleanerDisabled: String = "Disabled",
	val kpiCnameUncloaked: String = "CNAME Uncloaked",
	val kpiCnameDepth: String = "Depth",
	val kpiUncloakingOff: String = "Disabled",
	val chartTitle24h: String = "24h Activity",
	val chartTotalLine: String = "Total",
	val chartFilteredLine: String = "Blocked",
	val chartAllowedLine: String = "Allowed",
	val chartPeakPerHr: String = "Peak",
	val chartPerHrSuffix: String = "/hr",
	val chartTapHint: String = "Tap or drag for hourly stats",
	val strippedParamsTitle: String = "Stripped Trackers",
	val strippedParamsEmpty: String = "No tracking params stripped yet.",
	val topAppsTitle: String = "Top Apps",
	val topAppsEmpty: String = "Stats appear as apps use the network.",
	val topAppsTapHint: String = "Tap an app to view its requests",
	val periodAll: String = "All",
	val shareOfAllBlocks: String = "of all blocked",
	val shareShort: String = "of blocks",
	val sortMostBlocked: String = "Most Blocked",
	val sortBlockRate: String = "Block %",
	val sortTotal: String = "Total",
	val sortAllowed: String = "Allowed",
	val topDomainsTitle: String = "Top Domains",
	val topDomainsEmpty: String = "No domain stats for this filter.",
	val topRuleSourcesTitle: String = "Top Blocklists & Rules",
	val topRuleSourcesEmpty: String = "No blocked rule sources yet.",
	val dayShort: String = "d",
	val chartTitle7d: String = "7-Day Activity",
	val chartTitle30d: String = "30-Day Activity",
	val excludeAppsChip: String = "Exclude",
	val excludeAppsTitle: String = "Exclude from global stats",
	val excludeAppsDesc: String = "Hide noisy apps to see the real block rate for the rest of your device.",
	val whatIfRateLabel: String = "Without excluded",
	val excludedPrefix: String = "Excluded",
	val excludedTag: String = "Hidden",
	val retryStormTitle: String = "Retry Storms (last hour)",
	val retryStormDesc: String = "Apps repeatedly hitting blocked domains inflate your global block %.",
	val retryEveryPrefix: String = "every",
	val targetsLabel: String = "targets",
	val totalLabel: String = "total",
	val blockedLabel: String = "blocked",
	val firewallOn: String = "Firewalled",
	val firewallOff: String = "Firewall",
	val trackCleanerTitle: String = "URL Tracker Cleaner",
	val trackStripToggle: String = "Strip tracking params",
	val trackRulesDesc: String = "Comma-separated names or wildcards (utm_*, fbclid). +%d list rules.",
	val trackPatternsLabel: String = "Parameter patterns",

	// Advanced Hub
	val advancedTitle: String = "Advanced",
	val advBlocklists: String = "Blocklists",
	val advCustomRules: String = "Custom Rules",
	val advHttpsFiltering: String = "HTTPS & Root CA",
	val advAppsPolicy: String = "Apps & Firewall",
	val advProxies: String = "App Proxies",
	val advNetworksDns: String = "Networks & DNS",
	val advEngineConfig: String = "Engine Config",
	val advAutoSyncEvery: String = "Sync every",
	val advAutoSyncOff: String = "Auto-sync off",
	val advBypassed: String = "bypassed",
	val advHttpsActiveShort: String = "Active • CA trusted",
	val advHttpsInstallShort: String = "CA ready — install .crt",
	val advHttpsConfigShort: String = "Set up Root CA for URL rules",
	val advNetworksSub: String = "DNS, DoH & Wi-Fi / Mobile rules",

	// Blocklists SubView
	val blTabActive: String = "ACTIVE",
	val blTabCatalog: String = "CATALOG",
	val blTabAutoSync: String = "AUTO-SYNC",
	val blSearchHint: String = "Filter lists...",
	val blGhSearchHint: String = "Search GitHub lists...",
	val blTapBrowse: String = "tap to browse",
	val blAutoTitle: String = "Auto-Update Lists",
	val blAutoSub: String = "Update enabled lists in background",
	val blIntervalTitle: String = "Update Interval",
	val blIntervalEvery: String = "Every %dh",
	val blIntervalDaily: String = "Daily",
	val blIntervalWeekly: String = "Weekly",
	val blCustomHoursLabel: String = "Custom hours (1–720)",
	val blSyncNow: String = "Sync Now",
	val blPendingSync: String = "Pending",
	val blLastSync: String = "Last sync",
	val blNoFiles: String = "No .txt or hosts files found.",
	val blTapDownload: String = "tap to add",
	val blTapEnable: String = "Enable to download",
	val blAddUrlTitle: String = "Add List by URL",
	val blCustomNameLabel: String = "Name (optional)",
	val blHttpsOnlyErr: String = "Only HTTPS URLs allowed",
	val blDirectUrlLabel: String = "HTTPS URL (.txt / hosts)",
	val blDownloadEnable: String = "Add & Sync",
	val catAdsTrackers: String = "Ads & Trackers",
	val catMobileAds: String = "Mobile Ads",
	val catPrivacy: String = "Privacy",
	val catSecurity: String = "Security",
	val catWebRoutes: String = "Web & Routes",
	val catCustomUrl: String = "Custom URL",
	val catCustomLocal: String = "Local File",

	// Custom Rules SubView & Editor
	val rulesSearchHint: String = "Search rules...",
	val rulesTabAll: String = "ALL",
	val rulesTabBlocked: String = "BLOCKED",
	val rulesTabAllowed: String = "ALLOWED",
	val rulesTabRoutes: String = "ROUTES",
	val rulesEmpty: String = "No custom rules yet. Tap + to add one.",
	val ruleNewTitle: String = "New Rule",
	val ruleEditTitle: String = "Edit Rule",
	val ruleAction: String = "Action",
	val ruleBlock: String = "Block",
	val ruleAllowException: String = "Allow",
	val ruleScope: String = "Scope",
	val ruleDomain: String = "Domain",
	val ruleUrlRoute: String = "URL / Route",
	val ruleMatchMode: String = "Match",
	val ruleModeExact: String = "Exact",
	val ruleModeWildcard: String = "Wildcard",
	val ruleModeRegex: String = "Regex",
	val ruleRouteTag: String = "ROUTE",
	val ruleAppsScope: String = "Apps",
	val ruleAllApps: String = "All apps",
	val ruleSelectedApps: String = "Selected apps",
	val ruleAppsUnit: String = "apps",
	val ruleHintRegex: String = "Regex (^https?://site\\.com/ad/)",
	val ruleHintRouteWild: String = "Wildcard route (site.com/ad*)",
	val ruleHintRouteExact: String = "Exact route (site.com/ad)",
	val ruleHintHostWild: String = "Wildcard (*.doubleclick.net)",
	val ruleHintHostExact: String = "Domain (ads.example.com)",
	val ruleRouteNote: String = "Host resolves via DNS; proxy blocks matching paths.",
	val ruleNoteLabel: String = "Note (optional)",
	val ruleTesterTitle: String = "Pattern Tester",
	val ruleTestInput: String = "Test URL or domain",
	val ruleTestEnter: String = "Enter a pattern above",
	val ruleTestInvalidRegex: String = "Invalid regex",
	val ruleTestMatchAllow: String = "MATCH → Allowed",
	val ruleTestMatchBlock: String = "MATCH → Blocked",
	val ruleTestNoMatch: String = "NO MATCH",

	// HTTPS Setup SubView
	val httpsTitle: String = "HTTPS Filtering",
	val httpsEnableTitle: String = "HTTPS & URL Filtering",
	val httpsEnableSub: String = "Decrypt HTTPS in selected apps for path rules, CSS & WebSockets",
	val httpsStripQuicTitle: String = "Block QUIC / HTTP3 Bypass",
	val httpsStripQuicSub: String = "Strip DNS HTTPS/SVCB records so browsers use local proxy",
	val httpsCaTitle: String = "Root CA Certificate",
	val httpsCaInstalled: String = "User CA Store: INSTALLED",
	val httpsCaNotInstalled: String = "User CA Store: NOT INSTALLED",
	val httpsValidUntil: String = "Valid until",
	val httpsCaNotGenerated: String = "Not generated yet",
	val httpsInstallGuide: String = "1. Generate CA (once) and save .crt.\n2. Security Settings → Encryption & credentials → Install certificate → CA certificate.\n3. Confirm 'Install anyway' and pick TrueBlock-Root-CA.crt.\n4. Turn off Secure DNS in Chrome if it bypasses local DNS.",
	val httpsGenCa: String = "1. Generate CA",
	val httpsRegenCa: String = "1. Regenerate CA",
	val httpsSaveCrt: String = "2. Save .crt",
	val httpsOpenSec: String = "3. Security Settings",
	val httpsRecheck: String = "Re-check",
	val httpsPinnedTitle: String = "SSL-Pinned Bypass Cache",
	val httpsPinnedSub: String = "%d hosts bypassed after TLS rejection",
	val httpsClearPinned: String = "Clear Cache",

	// Apps & Proxies
	val proxiesShort: String = "Proxies",
	val appsSearchHint: String = "Search apps...",
	val appsBypass: String = "Bypass",
	val appsProxy: String = "Proxy",
	val appsTabInstalled: String = "INSTALLED",
	val appsTabSystem: String = "SYSTEM",
	val appsFwWifi: String = "FW Wi-Fi",
	val appsFwMobile: String = "FW Mobile",
	val showSystemApps: String = "Show system apps",
	val appsHttpsRejected: String = "Rejects CA certificate — using DNS domain filtering only",
	val appsHttpsMayNotTrust: String = "Most non-browser apps ignore user CA on Android 7+ and fall back to DNS",
	val proxiesAdd: String = "Add",
	val proxiesDesc: String = "Route all or selected apps via SOCKS5 / HTTP CONNECT with leak protection.",
	val proxiesEmpty: String = "No proxies configured yet.",
	val proxiesAllApps: String = "All apps",
	val proxiesSelectedApps: String = "selected",
	val proxiesHosts: String = "Hosts",
	val proxiesPorts: String = "Ports",
	val proxyTagAuth: String = "Auth",
	val proxyTagRemoteDns: String = "Remote DNS",
	val proxyTagUdpRelay: String = "UDP Relay",
	val proxyTagNoUdpLeak: String = "No UDP Leak",
	val proxyNewTitle: String = "New Proxy",
	val proxyEditTitle: String = "Edit Proxy",
	val proxyProfileName: String = "Name",
	val proxyNameHint: String = "e.g. SOCKS5 Proxy",
	val proxyHostIp: String = "Host / IP",
	val proxyPort: String = "Port",
	val proxyUsername: String = "Username",
	val proxyPassword: String = "Password",
	val proxyRemoteDnsTitle: String = "Remote DNS",
	val proxyRemoteDnsSub: String = "Resolve hostnames via proxy",
	val proxyUdpRelayTitle: String = "UDP Relay (SOCKS5)",
	val proxyUdpRelaySub: String = "Proxy calls, games & QUIC",
	val proxyBlockUdpTitle: String = "Block Unproxied UDP",
	val proxyBlockUdpSub: String = "Prevent IP leaks if UDP relay fails",
	val proxyAppRouting: String = "App Routing",
	val proxySelectedAppsBtn: String = "Selected",
	val proxyChooseApps: String = "Choose Apps",
	val proxyHostFilter: String = "Host Filter",
	val proxySelectAppsTitle: String = "Select Apps",
)

@Immutable
data class SysStrings(
	// Networks & DNS
	val netUpstreamTitle: String = "Upstream DNS",
	val netCustomDns: String = "Custom DNS / DoH",
	val netPrimaryDns: String = "Primary DNS IPv4",
	val netSecondaryDns: String = "Secondary DNS (optional)",
	val netCustomDoh: String = "DoH URL (https://...)",
	val netDohTitle: String = "DNS-over-HTTPS (DoH)",
	val netDohSub: String = "Encrypt DNS over HTTPS",
	val netStrictDohTitle: String = "Strict DoH",
	val netStrictDohSub: String = "No plain DNS fallback. Off for captive portals.",
	val netWifiSection: String = "Wi-Fi",
	val netWifiProtTitle: String = "Protect on Wi-Fi",
	val netWifiProtSub: String = "Keep filtering on Wi-Fi",
	val netWifiOverrideTitle: String = "Custom Wi-Fi DNS",
	val netWifiOverrideSub: String = "Separate DNS / DoH on Wi-Fi",
	val netWifiDohTitle: String = "DoH on Wi-Fi",
	val netWifiDohSub: String = "Encrypt DNS on Wi-Fi",
	val netDohOptional: String = "DoH URL (blank = main)",
	val netMobileSection: String = "Mobile Data",
	val netMobileProtTitle: String = "Protect on Mobile",
	val netMobileProtSub: String = "Filter on cellular networks",
	val netMobileOverrideTitle: String = "Custom Mobile DNS",
	val netMobileOverrideSub: String = "Separate DNS / DoH on cellular",
	val netMobileDohTitle: String = "DoH on Mobile",
	val netMobileDohSub: String = "Encrypt DNS on cellular",

	// Engine Config
	val engLiveNote: String = "Applies live • Proxy: %d • L3: %s",
	val engSecTunnel: String = "1. Tunnel & L3 Router",
	val engClientIp: String = "TUN IPv4",
	val engDnsIp: String = "DNS IPv4",
	val engMtu: String = "MTU (1280–9000)",
	val engDnsThreads: String = "DNS Threads (2–32)",
	val engL3Mode: String = "L3 Capture (0.0.0.0/0)",
	val engL3Auto: String = "Auto (Proxy/FW)",
	val engL3Always: String = "Always On",
	val engL3Off: String = "DNS + Proxy Only",
	val engIpv6Title: String = "Sinkhole IPv6",
	val engIpv6Sub: String = "Block IPv6 leaks outside VPN",
	val engSecDns: String = "2. DNS & CNAME",
	val engBlockedDnsType: String = "Blocked DNS Reply",
	val engDnsNoData: String = "Empty NODATA",
	val engDnsCacheEntries: String = "Cache Size",
	val engDnsCacheTtl: String = "Cache TTL (s)",
	val engDnsTimeout: String = "Timeout (ms)",
	val engCnameDepth: String = "Max CNAME Depth",
	val engCnameTitle: String = "CNAME Uncloaking",
	val engCnameSub: String = "Block hidden tracker aliases in DNS",
	val engSecParams: String = "3. URL Tracker Cleaner",
	val engStripParamsTitle: String = "Strip Tracking Params",
	val engStripParamsSub: String = "Removes utm_*, fbclid, gclid + %d list rules",
	val engSecCosmetic: String = "4. Cosmetic CSS (##)",
	val engCosmeticTitle: String = "Inject Cosmetic CSS",
	val engCosmeticSub: String = "Hide ad elements in HTML (%d selectors)",
	val engMaxCssLabel: String = "Max Selectors (50–5000)",
	val engCustomCssLabel: String = "Custom Global CSS",
	val engSecTimeouts: String = "5. TLS & Socket Timeouts",
	val engConnectTimeout: String = "Connect (ms)",
	val engReadTimeout: String = "Read (ms)",
	val engCertDays: String = "Leaf Cert Days (1–397)",
	val engSecDb: String = "6. Database Batching",
	val engFlushDelay: String = "Flush Delay (ms)",
	val engMaxBatch: String = "Max Batch Rows",
	val engMaxRaw: String = "Max Live Rows (1000–500000)",

	// Settings & Backup
	val settingsTitle: String = "Settings",
	val secAppearance: String = "Appearance",
	val accentColor: String = "Accent Color",
	val themeMode: String = "Theme",
	val themeModeDesc: String = "OLED black, dark, or light",
	val themeOled: String = "OLED Black",
	val themeDark: String = "Dark",
	val themeLight: String = "Light",
	val languageTitle: String = "Language",
	val languageSystem: String = "System Default",
	val secAutomation: String = "Automation & Storage",
	val startOnBoot: String = "Start on Boot",
	val startOnBootSub: String = "Auto-start VPN after reboot",
	val autoUpdateLists: String = "Auto-Update Lists",
	val recordRawStream: String = "Log Live Stream",
	val recordRawStreamSub: String = "Keep recent raw requests",
	val dbRetentionLimit: String = "Database Limit",
	val dbRetentionDesc: String = "Max grouped traffic entries",
	val openEngineConfig: String = "Engine Config",
	val secBackup: String = "Backup & Restore",
	val exportBackup: String = "Export",
	val importBackup: String = "Import",
	val secAbout: String = "About",
	val aboutBuild: String = "build",
	val aboutDesc: String = "Local VPN DNS, CNAME uncloaking, HTTPS/WebSocket filter, Cosmetic CSS, tracker cleaner, per-app proxy & firewall.",
	val aboutLoadedRam: String = "In RAM",
	val aboutParamsUnit: String = "params",
	val checkUpdates: String = "Check Updates",
	val upToDate: String = "Up to date",
	val updateChecking: String = "Checking releases...",
	val updateDownloading: String = "Downloading",
	val updateDownloadInstall: String = "Download & Install",
	val updateAutoCheck: String = "Auto-check updates",
	val updateAutoCheckSub: String = "Check for new versions every hour",
	val updateTestBuild: String = "Test build",
	val backupImportTitle: String = "Import Backup",
	val backupExportTitle: String = "Export Backup",
	val backupImportDesc: String = "Select sections to restore:",
	val backupExportDesc: String = "Select sections to include:",
	val backupListsRulesOnly: String = "Lists & Rules",
	val backupConfigOnly: String = "Config Only",
	val backupListsSub: String = "Subscribed & custom blocklists",
	val backupRulesSub: String = "Exact, wildcard, regex & route rules",
	val backupGeneralTitle: String = "General & Engine",
	val backupGeneralSub: String = "Theme, HTTPS, CSS, cleaner & tuning",
	val backupDnsTitle: String = "DNS & Networks",
	val backupDnsSub: String = "DNS, DoH & Wi-Fi / Mobile rules",
	val backupAppsTitle: String = "Apps, Firewall & Proxies",
	val backupAppsSub: String = "Bypass, HTTPS apps, firewall & proxies",
	val backupNotInFile: String = "Not in backup file",
	val backupImportConfirm: String = "Import",
	val backupExportConfirm: String = "Export",

	// Notifications & Quick Settings Tile
	val notifActive: String = "Active",
	val notifStopped: String = "Stopped",
	val notifPaused: String = "Paused",
	val notifSnoozed: String = "Snoozed",
	val notifFilteringStopped: String = "Filtering stopped",
	val notifProtectionPaused: String = "Protection paused",
	val notifPausedOn: String = "Paused on",
	val notifSession: String = "Session",
	val notifParams: String = "Params",
	val notifChannelName: String = "TrueBlock Protection",
	val notifChannelDesc: String = "Local VPN filtering status",
	val notifUpdateChannelName: String = "App Updates",
	val notifUpdateChannelDesc: String = "Notifications about new TrueBlock releases",
	val notifUpdateTitle: String = "New version available",
	val notifUpdateBody: String = "Tap to open Settings and update",
	val tileOff: String = "Off",

	// Toast / Status messages
	val msgVpnDenied: String = "VPN permission denied",
	val msgCaNotGen: String = "Root CA not generated",
	val msgFileOpenFailed: String = "Cannot open file",
	val msgCaSaved: String = "CA certificate saved",
	val msgSaveFailed: String = "Save failed",
	val msgBackupExported: String = "Backup exported",
	val msgExportFailed: String = "Export failed",
	val msgFileEmpty: String = "File is empty",
	val msgImportError: String = "Import error",
	val msgCopied: String = "Copied",
	val msgCopiedToClipboard: String = "Copied to clipboard",
	val msgTrackRulesUpdated: String = "Tracker rules updated",
	val msgSnoozedFor: String = "Snoozed for",
	val msgResumed: String = "Protection resumed",
	val msgTrackStatsCleared: String = "Tracker stats cleared",
	val msgSavedAllow: String = "Allow rule saved",
	val msgSavedBlock: String = "Block rule saved",
	val msgHistoryCleared: String = "History cleared",
	val msgSyncStopped: String = "Sync stopped",
	val msgSyncError: String = "Sync error",
	val msgUpdated: String = "updated",
	val msgUpdateFailed: String = "Update failed",
	val msgListsUpdated: String = "Blocklists updated",
	val msgAddedSynced: String = "Added & synced",
	val msgDownloadFailed: String = "Download failed",
	val msgListImported: String = "Imported",
	val msgGhSearchFailed: String = "GitHub search failed",
	val msgRepoTreeFailed: String = "Failed to load repo",
	val msgCaGenerated: String = "CA generated — save & install .crt",
	val msgProxySaved: String = "Proxy saved",
	val msgProxyRemoved: String = "Proxy removed",
	val msgRoutedVia: String = "Routed via",
	val msgRemovedFrom: String = "Removed from",
	val msgProxyOk: String = "OK",
	val msgProxyFailed: String = "failed",
	val msgUnreachable: String = "Unreachable",
	val msgDefaultsRestored: String = "Defaults restored",
	val msgRulesImported: String = "Imported %d rules",
	val msgBackupImported: String = "Backup imported",
	val msgLatestVersion: String = "Already up to date",
	val msgNetworkError: String = "Network error",
	val msgUpdateCheckFailed: String = "Update check failed",
	val msgEnableUnknownApps: String = "Allow 'Install unknown apps', then tap Install",
	val msgInstallerError: String = "Installer error",
)

@Immutable
data class AppStrings(
	val main: MainStrings = MainStrings(),
	val tools: ToolsStrings = ToolsStrings(),
	val sys: SysStrings = SysStrings(),
) {
	val navHome: String get() = main.navHome
	val homeBlockedPrefix: String get() = main.homeBlockedPrefix
	val proxiesAdd: String get() = tools.proxiesAdd
	val settingsTitle: String get() = sys.settingsTitle
	val languageSystem: String get() = sys.languageSystem
}

val ENGLISH_STRINGS = AppStrings()

val LocalAppStrings = staticCompositionLocalOf { ENGLISH_STRINGS }

@Composable
fun tr(): AppStrings = LocalAppStrings.current

object TranslationManager {
	const val CODE_SYSTEM = "system"

	val supportedLanguages: List<LanguageOption> = listOf(
		LanguageOption(CODE_SYSTEM, "System Default", "System Default", isSystem = true),
		LanguageOption("en", "English", "English"),
		LanguageOption("ru", "Русский", "Russian"),
		LanguageOption("uk", "Українська", "Ukrainian"),
		LanguageOption("be", "Беларуская", "Belarusian"),
		LanguageOption("kk", "Қазақша", "Kazakh"),
		LanguageOption("uz", "Oʻzbekcha", "Uzbek"),
		LanguageOption("az", "Azərbaycan", "Azerbaijani"),
		LanguageOption("ka", "ქართული", "Georgian"),
		LanguageOption("hy", "Հայերեն", "Armenian"),
		LanguageOption("ky", "Кыргызча", "Kyrgyz"),
		LanguageOption("tg", "Тоҷикӣ", "Tajik"),
		LanguageOption("ro", "Română", "Romanian / Moldovan"),
		LanguageOption("zh", "中文 (简体)", "Chinese (Simplified)"),
		LanguageOption("es", "Español", "Spanish"),
		LanguageOption("hi", "हिन्दी", "Hindi"),
		LanguageOption("ar", "العربية", "Arabic"),
		LanguageOption("pt", "Português", "Portuguese"),
		LanguageOption("fr", "Français", "French"),
		LanguageOption("de", "Deutsch", "German"),
		LanguageOption("ja", "日本語", "Japanese"),
		LanguageOption("ko", "한국어", "Korean"),
		LanguageOption("tr", "Türkçe", "Turkish"),
		LanguageOption("it", "Italiano", "Italian"),
		LanguageOption("pl", "Polski", "Polish"),
		LanguageOption("id", "Bahasa Indonesia", "Indonesian"),
		LanguageOption("vi", "Tiếng Việt", "Vietnamese"),
	)

	private val _builders: Map<String, () -> AppStrings> by lazy {
		HashMap<String, () -> AppStrings>(32).apply {
			put("en") { ENGLISH_STRINGS }
			putAll(CIS_TRANSLATION_BUILDERS)
			putAll(WORLD_TRANSLATION_BUILDERS)
		}
	}

	private val _cache = ConcurrentHashMap<String, AppStrings>(8)

	fun normalizeCode(rawCode: String, systemLocale: Locale = Locale.getDefault()): String {
		val clean = rawCode.trim().lowercase(Locale.ROOT)
		if (clean.isEmpty() || clean == CODE_SYSTEM) {
			val sysLang = systemLocale.language.lowercase(Locale.ROOT)
			return when (sysLang) {
				"mo", "md" -> "ro"
				"in" -> "id"
				"iw" -> "he"
				else -> if (_builders.containsKey(sysLang)) sysLang else "en"
			}
		}
		val base = clean.substringBefore('-').substringBefore('_')
		return when (base) {
			"mo", "md" -> "ro"
			"in" -> "id"
			else -> if (_builders.containsKey(base)) base else "en"
		}
	}

	fun resolve(languageCode: String, systemLocale: Locale = Locale.getDefault()): AppStrings {
		val resolvedCode = normalizeCode(languageCode, systemLocale)
		return _cache.computeIfAbsent(resolvedCode) { code ->
			_builders[code]?.invoke() ?: ENGLISH_STRINGS
		}
	}

	fun displayNameFor(languageCode: String, strings: AppStrings): String {
		if (languageCode.isBlank() || languageCode.equals(CODE_SYSTEM, ignoreCase = true)) {
			val auto = normalizeCode(CODE_SYSTEM)
			val autoOpt = supportedLanguages.firstOrNull { it.code == auto }
			return if (autoOpt != null) "${strings.sys.languageSystem} (${autoOpt.nativeName})" else strings.sys.languageSystem
		}
		return supportedLanguages.firstOrNull { it.code.equals(languageCode, ignoreCase = true) }?.nativeName
			?: languageCode
	}

	fun localizeTransport(raw: String, s: AppStrings): String = when (raw) {
		"Mobile" -> s.main.transportMobile
		"Default", "Unknown" -> s.main.transportDefault
		else -> raw
	}

	fun localizeBlocklistCategory(raw: String, s: AppStrings): String = when (raw) {
		"Ads & Trackers" -> s.tools.catAdsTrackers
		"Mobile Ads" -> s.tools.catMobileAds
		"Privacy" -> s.tools.catPrivacy
		"Security" -> s.tools.catSecurity
		"Web Routes & Ads" -> s.tools.catWebRoutes
		"Custom URL" -> s.tools.catCustomUrl
		"Custom Local" -> s.tools.catCustomLocal
		else -> raw
	}

	fun localizeRuleSource(raw: String, s: AppStrings): String {
		if (raw == "Per-App Firewall") return s.main.ruleSourceFirewall
		if (raw == "Custom Rule") return s.main.ruleSourceCustom
		if (raw == "System DNS") return s.main.systemDnsLabel
		if (raw.startsWith("Custom Rule (")) {
			val inner = raw.removePrefix("Custom Rule (")
			val localizedInner = inner
				.replace("Allowed", s.main.filterAllowed)
				.replace("Blocked", s.main.filterBlocked)
				.replace("Exact", s.tools.ruleModeExact)
				.replace("Wildcard", s.tools.ruleModeWildcard)
				.replace("Regex", s.tools.ruleModeRegex)
				.replace(" • Route", " • ${s.tools.ruleRouteTag}")
			return "${s.main.ruleSourceCustom} ($localizedInner"
		}
		return raw
	}
}
