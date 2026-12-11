package com.example.automation

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.delay

data class AutomationStepResult(
    val success: Boolean,
    val message: String,
    val verifiedResultsPresent: Boolean = false
)

class YouTubeAutomationHandler(
    private val context: Context,
    private val appDiscoveryEngine: AppDiscoveryEngine
) {
    suspend fun searchOnYouTube(query: String): AutomationStepResult {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return AutomationStepResult(false, "Search query was empty.")
        }

        // Dynamically locate YouTube via PackageManager rather than hardcoding
        val ytApp = appDiscoveryEngine.findAppByQuery("YouTube")
            ?: return AutomationStepResult(
                success = false,
                message = "YouTube is not installed or not discoverable on this device."
            )

        val a11y = JarvisAccessibilityService.instance
        if (a11y == null) {
            // Fall back to explicit Android search Intent targeted at the discovered YouTube package
            val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage(ytApp.packageName)
                putExtra("query", cleanQuery)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launched = runCatching {
                context.startActivity(searchIntent)
            }.isSuccess
            return if (launched) {
                AutomationStepResult(
                    success = true,
                    message = "Opened YouTube search intent for \"$cleanQuery\". Enable Accessibility Service for live UI verification.",
                    verifiedResultsPresent = false
                )
            } else {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(cleanQuery)}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val webOk = runCatching { context.startActivity(webIntent) }.isSuccess
                AutomationStepResult(
                    success = webOk,
                    message = if (webOk) {
                        "Opened YouTube web search for \"$cleanQuery\"."
                    } else {
                        "Failed to open YouTube search."
                    },
                    verifiedResultsPresent = false
                )
            }
        }

        // 1. Launch discovered YouTube app
        val launchRes = appDiscoveryEngine.launchApp(ytApp.packageName)
        if (launchRes.isFailure) {
            return AutomationStepResult(false, "Failed to launch YouTube: ${launchRes.exceptionOrNull()?.message}")
        }

        // 2. Wait for YouTube window to become active
        var windowReady = false
        repeat(10) {
            delay(350L)
            if (a11y.currentPackageName == ytApp.packageName) {
                windowReady = true
                return@repeat
            }
        }
        if (!windowReady) {
            return AutomationStepResult(false, "YouTube did not come to the foreground within timeout.")
        }
        delay(500L)

        // 3. Locate & tap search interface
        val clickedSearch = a11y.clickNodeByTextOrDesc("Search") ||
            a11y.clickNodeByViewIdContains("menu_item_search") ||
            a11y.clickNodeByViewIdContains("search")
        if (!clickedSearch) {
            return AutomationStepResult(false, "YouTube opened, but the search button was not exposed to accessibility.")
        }
        delay(550L)

        // 4. Enter search query into search field & submit
        val typed = a11y.enterTextInFocusedOrEditable(cleanQuery, "search") ||
            a11y.enterTextInFocusedOrEditable(cleanQuery, null)
        if (!typed) {
            return AutomationStepResult(false, "Could not type into the YouTube search field.")
        }
        delay(600L)

        // Attempt explicit search submission fallback if IME enter didn't trigger navigation
        a11y.clickNodeByTextOrDesc(cleanQuery)
        delay(1400L)

        // 5. Verify search results appeared on screen
        val screenLines = a11y.readScreenSummary(30)
        val hasQueryOrResults = screenLines.size >= 3 &&
            (a11y.screenContainsText(cleanQuery.split(" ").first()) || a11y.countVisibleNodes() >= 5)

        return if (hasQueryOrResults) {
            AutomationStepResult(
                success = true,
                message = "YouTube search results for \"$cleanQuery\" are now displayed.",
                verifiedResultsPresent = true
            )
        } else {
            AutomationStepResult(
                success = false,
                message = "Entered \"$cleanQuery\" in YouTube, but could not verify result cards on screen.",
                verifiedResultsPresent = false
            )
        }
    }
}
