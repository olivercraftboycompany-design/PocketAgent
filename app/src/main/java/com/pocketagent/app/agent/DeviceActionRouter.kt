package com.pocketagent.app.agent

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.pocketagent.app.service.AgentAccessibilityService
import java.net.URLEncoder

data class ActionOutcome(
    val badge: String,
    val message: String
)

class DeviceActionRouter(private val context: Context) {

    fun readScreenTextIfAvailable(): String? {
        return AgentAccessibilityService.instance?.getScreenTextSummary()
    }

    fun tryExecute(rawInput: String): ActionOutcome? {
        val text = rawInput.trim()
        val lower = text.lowercase()

        // Navigation commands
        when {
            lower == "home" || lower == "go home" -> {
                val ok = requireAccessibility()?.goHome() == true
                return ActionOutcome(
                    badge = "NAV: HOME",
                    message = if (ok) "Navigated to Home screen." else accessibilityDisabledMessage()
                )
            }

            lower == "back" || lower == "go back" -> {
                val ok = requireAccessibility()?.goBack() == true
                return ActionOutcome(
                    badge = "NAV: BACK",
                    message = if (ok) "Pressed Back." else accessibilityDisabledMessage()
                )
            }

            lower == "recents" || lower == "recent apps" || lower == "open recents" -> {
                val ok = requireAccessibility()?.openRecents() == true
                return ActionOutcome(
                    badge = "NAV: RECENTS",
                    message = if (ok) "Opened Recent Apps." else accessibilityDisabledMessage()
                )
            }
        }

        // Read screen nodes
        if (lower.contains("read screen") || lower.contains("what's on my screen") ||
            lower.contains("whats on my screen") || lower == "screen text"
        ) {
            val service = requireAccessibility()
                ?: return ActionOutcome("READ SCREEN", accessibilityDisabledMessage())
            val summary = service.getScreenTextSummary()
            return ActionOutcome("SCREEN READ", summary)
        }

        // Swipe / scroll gestures
        if (lower.contains("swipe up") || lower.contains("scroll down")) {
            val service = requireAccessibility()
                ?: return ActionOutcome("SWIPE", accessibilityDisabledMessage())
            val dm = context.resources.displayMetrics
            val x = dm.widthPixels * 0.5f
            val ok = service.performSwipe(x, dm.heightPixels * 0.72f, x, dm.heightPixels * 0.28f)
            return ActionOutcome(
                badge = "GESTURE: SWIPE UP",
                message = if (ok) "Swiped up to scroll down." else "Gesture dispatch failed."
            )
        }

        if (lower.contains("swipe down") || lower.contains("scroll up")) {
            val service = requireAccessibility()
                ?: return ActionOutcome("SWIPE", accessibilityDisabledMessage())
            val dm = context.resources.displayMetrics
            val x = dm.widthPixels * 0.5f
            val ok = service.performSwipe(x, dm.heightPixels * 0.30f, x, dm.heightPixels * 0.75f)
            return ActionOutcome(
                badge = "GESTURE: SWIPE DOWN",
                message = if (ok) "Swiped down to scroll up." else "Gesture dispatch failed."
            )
        }

        // Click / tap element by label
        val tapMatch = Regex("^(?:tap|click|press)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (tapMatch != null) {
            val target = tapMatch.groupValues[1].trim()
            val service = requireAccessibility()
                ?: return ActionOutcome("TAP", accessibilityDisabledMessage())
            val ok = service.clickByText(target)
            return ActionOutcome(
                badge = "TAP: $target",
                message = if (ok) "Tapped \"$target\"." else "Could not find a screen element matching \"$target\"."
            )
        }

        // Type text into focused input
        val typeMatch = Regex("^type\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (typeMatch != null) {
            val content = typeMatch.groupValues[1]
            val service = requireAccessibility()
                ?: return ActionOutcome("TYPE TEXT", accessibilityDisabledMessage())
            val ok = service.typeIntoFocusedInput(content)
            return ActionOutcome(
                badge = "SET TEXT",
                message = if (ok) "Typed \"$content\" into the active input." else "No editable input field is currently focused."
            )
        }

        // Open web URL or search
        val searchMatch = Regex("^(?:search|google|research)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (searchMatch != null) {
            val query = searchMatch.groupValues[1].trim()
            val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
            val url = "https://www.google.com/search?q=$encoded"
            val launched = openUrl(url)
            return ActionOutcome(
                badge = "WEB SEARCH",
                message = if (launched) "Opened web search for \"$query\"." else "Could not launch a browser."
            )
        }

        val urlMatch = Regex("^(?:open url|visit)\\s+(https?://\\S+)$", RegexOption.IGNORE_CASE).find(text)
        if (urlMatch != null) {
            val url = urlMatch.groupValues[1]
            val launched = openUrl(url)
            return ActionOutcome(
                badge = "OPEN URL",
                message = if (launched) "Opened $url." else "Could not open URL."
            )
        }

        // Open installed app by name
        val openAppMatch = Regex("^(?:open|launch)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (openAppMatch != null) {
            val requestedName = openAppMatch.groupValues[1].trim()
            val pkg = findInstalledPackage(requestedName)
            return if (pkg != null) {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    ActionOutcome("OPEN APP", "Launched $requestedName.")
                } else {
                    ActionOutcome("OPEN APP", "Found package $pkg but it has no launchable activity.")
                }
            } else {
                ActionOutcome("OPEN APP", "Couldn't find an installed app matching \"$requestedName\".")
            }
        }

        return null
    }

    private fun requireAccessibility(): AgentAccessibilityService? {
        return AgentAccessibilityService.instance
    }

    private fun accessibilityDisabledMessage(): String {
        return "Accessibility Service is disabled. Open Permissions Hub to enable PocketAgent Device Control."
    }

    private fun openUrl(url: String): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun findInstalledPackage(appName: String): String? {
        val pm = context.packageManager
        val normalized = appName.lowercase()
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)
        // Exact label match first, then substring match.
        val exact = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase() == normalized
        }
        if (exact != null) return exact.activityInfo.packageName

        val partial = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase().contains(normalized)
        }
        return partial?.activityInfo?.packageName
    }
}
