package com.nfcraft.feature.tasks

import com.nfcraft.core.model.TaskCategory

/** Stable smart automation & webhook task identities (w10/1..w10/22). */
object SmartAutomationTasks {
    val catalog = listOf(
        task(TaskCategory.SMART_AUTOMATION, 1, "Webhook JSON POST", "url:TEXT jsonBody:TEXT bearerToken:TEXT?"),
        task(TaskCategory.SMART_AUTOMATION, 2, "Home Assistant service", "baseUrl:TEXT domain:TEXT service:TEXT entityId:TEXT token:TEXT"),
        task(TaskCategory.SMART_AUTOMATION, 3, "Discord or Slack webhook", "webhookUrl:TEXT message:TEXT username:TEXT?"),
        task(TaskCategory.SMART_AUTOMATION, 4, "Set variable", "name:TEXT value:TEXT"),
        task(TaskCategory.SMART_AUTOMATION, 5, "Increment counter", "name:TEXT step:NUMBER?"),
        task(TaskCategory.SMART_AUTOMATION, 6, "Toggle variable", "name:TEXT valueA:TEXT valueB:TEXT"),
        task(TaskCategory.SMART_AUTOMATION, 7, "Speak text (TTS)", "text:TEXT rate:NUMBER?"),
        task(TaskCategory.SMART_AUTOMATION, 8, "Open deep link URI", "uri:TEXT"),
        task(TaskCategory.SMART_AUTOMATION, 9, "Launch Pomodoro timer", "minutes:NUMBER label:TEXT?"),
        task(TaskCategory.SMART_AUTOMATION, 10, "Morse code flashlight", "text:TEXT unitMs:NUMBER?"),
        task(TaskCategory.SMART_AUTOMATION, 11, "Play chime tone", "tone:ENUM?"),
        task(TaskCategory.SMART_AUTOMATION, 12, "Post TapForge notification", "title:TEXT body:TEXT"),
        task(TaskCategory.SMART_AUTOMATION, 13, "Append CSV log entry", "filename:TEXT row:TEXT"),
        task(TaskCategory.SMART_AUTOMATION, 14, "Show popup banner", "title:TEXT message:TEXT"),
        task(TaskCategory.SMART_AUTOMATION, 15, "Display QR card on screen", "text:TEXT title:TEXT?"),
        task(TaskCategory.SMART_AUTOMATION, 16, "Copy trigger payload", "prefix:TEXT?"),
        task(TaskCategory.SMART_AUTOMATION, 17, "Pick random option", "varName:TEXT optionsCsv:TEXT"),
        task(TaskCategory.SMART_AUTOMATION, 18, "Trigger saved card", "cardName:TEXT"),
        task(TaskCategory.SMART_AUTOMATION, 19, "Open web link", "url:TEXT"),
        task(TaskCategory.SMART_AUTOMATION, 20, "Save note to vault", "note:TEXT tag:TEXT?"),
        task(TaskCategory.SMART_AUTOMATION, 21, "Repeat N times", "count:NUMBER"),
        task(TaskCategory.SMART_AUTOMATION, 22, "End repeat", ""),
    )
}
