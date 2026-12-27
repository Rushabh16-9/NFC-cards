package com.tapforge.app.data

/**
 * 25 ready-to-use Smart Automation Card Recipes so users can immediately generate
 * NFC tags & QR codes that perform real-world work, or customize any step.
 */
data class AutomationTemplate(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val folder: String,
    val payload: Payload,
)

object TemplateCatalog {
    val all: List<AutomationTemplate> = listOf(
        AutomationTemplate(
            "desk_focus", "Desk Work Mode", "Productivity",
            "Mute ringer to vibrate, max brightness 75%, keep screen awake, launch Pomodoro 25m",
            "Work",
            Payload.Workflow("Desk Work Mode", listOf(
                WorkflowStep("w5/1", "Set ringer mode", listOf("vibrate")),
                WorkflowStep("w6/1", "Set brightness", listOf("190")),
                WorkflowStep("w6/15", "Keep screen awake", listOf("true")),
                WorkflowStep("w10/9", "Launch Pomodoro timer", listOf("25", "Deep Focus")),
                WorkflowStep("w10/12", "Post TapForge notification", listOf("Desk Mode Active", "25m focus session started")),
            )),
        ),
        AutomationTemplate(
            "sleep_mode", "Bedside Sleep Mode", "Home",
            "Dim screen, set alarm for 07:00, silent ringer, mute media, turn off auto-rotate",
            "Home",
            Payload.Workflow("Bedside Sleep Mode", listOf(
                WorkflowStep("w6/1", "Set brightness", listOf("15")),
                WorkflowStep("w5/1", "Set ringer mode", listOf("silent")),
                WorkflowStep("w5/13", "Mute media"),
                WorkflowStep("w6/5", "Rotate automatically", listOf("false")),
                WorkflowStep("w4/1", "Set alarm", listOf("7", "0", "Morning")),
                WorkflowStep("w10/7", "Speak text (TTS)", listOf("Good night. Sleep mode activated.")),
            )),
        ),
        AutomationTemplate(
            "car_drive", "Car Drive Station", "Travel",
            "Enable Bluetooth, max media volume, auto-rotate on, keep screen awake, start navigation",
            "Travel",
            Payload.Workflow("Car Drive Station", listOf(
                WorkflowStep("w2/1", "Bluetooth enabled", listOf("true")),
                WorkflowStep("w5/3", "Set media volume", listOf("15")),
                WorkflowStep("w6/5", "Rotate automatically", listOf("true")),
                WorkflowStep("w6/15", "Keep screen awake", listOf("true")),
                WorkflowStep("w10/11", "Play chime tone", listOf("notification")),
                WorkflowStep("w8/3", "Show toast", listOf("Drive mode ready!")),
            )),
        ),
        AutomationTemplate(
            "meeting_mute", "Meeting Instant Mute", "Productivity",
            "Switch to vibrate, mute media, dim screen, copy meeting status",
            "Work",
            Payload.Workflow("Meeting Instant Mute", listOf(
                WorkflowStep("w5/1", "Set ringer mode", listOf("vibrate")),
                WorkflowStep("w5/13", "Mute media"),
                WorkflowStep("w6/1", "Set brightness", listOf("80")),
                WorkflowStep("w8/3", "Show toast", listOf("Muted for meeting")),
            )),
        ),
        AutomationTemplate(
            "morning_brief", "Morning Briefing TTS", "Daily",
            "Speaks current time, battery level, Wi-Fi network, and chimes",
            "Home",
            Payload.Workflow("Morning Briefing", listOf(
                WorkflowStep("w10/11", "Play chime tone", listOf("notification")),
                WorkflowStep("w10/7", "Speak text (TTS)", listOf("Good morning! It is {{time}}. Battery is at {{battery}} percent on {{wifi_ssid}}.")),
                WorkflowStep("w10/14", "Show popup banner", listOf("Morning Brief", "Date: {{date}} · Battery: {{battery}}%")),
            )),
        ),
        AutomationTemplate(
            "habit_counter", "Habit / Coffee Tracker +1", "Tracking",
            "Increments persistent counter, logs CSV entry, and speaks/toasts total",
            "Tracking",
            Payload.Workflow("Habit Tracker +1", listOf(
                WorkflowStep("w10/5", "Increment counter", listOf("habit_count", "1")),
                WorkflowStep("w10/13", "Append CSV log entry", listOf("habits", "checkin,{{date}},{{habit_count}}")),
                WorkflowStep("w10/14", "Show popup banner", listOf("Logged!", "Total count is now {{habit_count}}")),
            )),
        ),
        AutomationTemplate(
            "ha_light_toggle", "Home Assistant Light Toggle", "Smart Home",
            "Calls Home Assistant REST API to toggle a light entity",
            "IoT",
            Payload.Workflow("Home Assistant Light", listOf(
                WorkflowStep("w10/2", "Home Assistant service", listOf("http://homeassistant.local:8123", "light", "toggle", "light.living_room", "YOUR_LONG_LIVED_TOKEN")),
                WorkflowStep("w5/8", "Vibrate", listOf("80")),
            )),
        ),
        AutomationTemplate(
            "discord_checkin", "Discord / Slack Check-In", "Webhooks",
            "Posts device check-in event with UID, date & battery to webhook",
            "Work",
            Payload.Workflow("Webhook Check-In", listOf(
                WorkflowStep("w10/3", "Discord or Slack webhook", listOf("https://discord.com/api/webhooks/YOUR_ID/YOUR_TOKEN", "Checked in at {{time}} from {{device_model}} (Battery {{battery}}%)", "TapForge")),
                WorkflowStep("w10/12", "Post TapForge notification", listOf("Check-In Sent", "Posted at {{time}}")),
            )),
        ),
        AutomationTemplate(
            "webhook_json", "Custom JSON API Trigger", "Webhooks",
            "Sends structured JSON payload to any REST API endpoint",
            "IoT",
            Payload.Workflow("API Webhook Trigger", listOf(
                WorkflowStep("w10/1", "Webhook JSON POST", listOf("https://httpbin.org/post", "{\"event\":\"scan\",\"uid\":\"{{uid}}\",\"ts\":\"{{timestamp}}\"}", "")),
                WorkflowStep("w8/3", "Show toast", listOf("Webhook dispatched")),
            )),
        ),
        AutomationTemplate(
            "desk_toggle", "Work / Relax Toggle Switch", "Smart Logic",
            "Flips persistent state between WORK and RELAX on every scan",
            "Work",
            Payload.Workflow("Work/Relax Toggle", listOf(
                WorkflowStep("w10/6", "Toggle variable", listOf("desk_state", "WORK", "RELAX")),
                WorkflowStep("w9/21", "If variable equals", listOf("desk_state", "WORK")),
                WorkflowStep("w5/1", "Set ringer mode", listOf("vibrate")),
                WorkflowStep("w6/1", "Set brightness", listOf("200")),
                WorkflowStep("w9/19", "Else"),
                WorkflowStep("w5/1", "Set ringer mode", listOf("normal")),
                WorkflowStep("w6/1", "Set brightness", listOf("100")),
                WorkflowStep("w9/20", "End if"),
            )),
        ),
        AutomationTemplate(
            "smart_battery_guard", "Smart Low-Battery Guard", "Smart Logic",
            "If battery < 25%, dims screen & opens battery saver; else max brightness",
            "System",
            Payload.Workflow("Battery Guard", listOf(
                WorkflowStep("w9/13", "If battery at least", listOf("25")),
                WorkflowStep("w6/1", "Set brightness", listOf("210")),
                WorkflowStep("w8/3", "Show toast", listOf("Battery healthy: {{battery}}%")),
                WorkflowStep("w9/19", "Else"),
                WorkflowStep("w6/1", "Set brightness", listOf("40")),
                WorkflowStep("w7/8", "Battery saver settings"),
                WorkflowStep("w9/20", "End if"),
            )),
        ),
        AutomationTemplate(
            "morse_sos", "SOS Morse Flashlight Beacon", "Emergency",
            "Blinks SOS in Morse code on camera LED and vibrates",
            "Safety",
            Payload.Workflow("SOS Beacon", listOf(
                WorkflowStep("w5/8", "Vibrate", listOf("250")),
                WorkflowStep("w10/10", "Morse code flashlight", listOf("SOS", "140")),
            )),
        ),
        AutomationTemplate(
            "pomodoro_25", "Pomodoro 25m Timer", "Productivity",
            "Starts 25m timer with Do Not Disturb prompt and chime",
            "Work",
            Payload.Workflow("Pomodoro 25m", listOf(
                WorkflowStep("w10/9", "Launch Pomodoro timer", listOf("25", "Pomodoro")),
                WorkflowStep("w5/1", "Set ringer mode", listOf("vibrate")),
                WorkflowStep("w10/11", "Play chime tone", listOf("notification")),
            )),
        ),
        AutomationTemplate(
            "kitchen_timer", "Kitchen 5-Min Egg Timer", "Home",
            "Starts 5-minute countdown timer and speaks confirmation",
            "Home",
            Payload.Workflow("5-Min Timer", listOf(
                WorkflowStep("w4/2", "Start timer", listOf("300", "Kitchen Timer")),
                WorkflowStep("w10/7", "Speak text (TTS)", listOf("Five minute timer started")),
            )),
        ),
        AutomationTemplate(
            "gym_workout", "Gym Interval Timer + Music", "Fitness",
            "Sets media volume 80%, starts 45s rest timer, logs workout",
            "Fitness",
            Payload.Workflow("Gym Workout", listOf(
                WorkflowStep("w5/3", "Set media volume", listOf("12")),
                WorkflowStep("w4/2", "Start timer", listOf("45", "Rest Interval")),
                WorkflowStep("w10/5", "Increment counter", listOf("gym_sets", "1")),
            )),
        ),
        AutomationTemplate(
            "quick_note_scan", "Scan-to-Vault Timestamp Note", "Tracking",
            "Logs the scanned tag/QR + timestamp into TapForge Note Vault & CSV",
            "Tracking",
            Payload.Workflow("Log Scan to Vault", listOf(
                WorkflowStep("w10/20", "Save note to vault", listOf("Scanned {{uid}} {{qr_text}} at {{timestamp}}", "scan")),
                WorkflowStep("w10/13", "Append CSV log entry", listOf("scans", "{{uid}},{{qr_text}}")),
            )),
        ),
        AutomationTemplate(
            "random_decision", "Randomizer / Lunch Picker", "Fun",
            "Picks a random choice from your options and announces it via TTS",
            "Fun",
            Payload.Workflow("Lunch Picker", listOf(
                WorkflowStep("w10/17", "Pick random option", listOf("pick", "Tacos,Sushi,Pizza,Salad,Burgers")),
                WorkflowStep("w10/7", "Speak text (TTS)", listOf("Today you should eat {{pick}}")),
            )),
        ),
        AutomationTemplate(
            "flashlight_toggle", "Flashlight On + Chime", "Utility",
            "Turns on device flashlight and vibrates briefly",
            "System",
            Payload.Workflow("Flashlight Pulse", listOf(
                WorkflowStep("w6/4", "Flashlight", listOf("true")),
                WorkflowStep("w5/8", "Vibrate", listOf("50")),
            )),
        ),
        AutomationTemplate(
            "day_night_auto", "Weekday Work vs Weekend Chill", "Smart Logic",
            "Checks if today is Mon–Fri; sets Vibrate on weekdays or Normal on weekends",
            "Work",
            Payload.Workflow("Weekday Routine", listOf(
                WorkflowStep("w9/23", "If weekday", listOf("MON,TUE,WED,THU,FRI")),
                WorkflowStep("w5/1", "Set ringer mode", listOf("vibrate")),
                WorkflowStep("w8/3", "Show toast", listOf("Weekday mode")),
                WorkflowStep("w9/19", "Else"),
                WorkflowStep("w5/1", "Set ringer mode", listOf("normal")),
                WorkflowStep("w8/3", "Show toast", listOf("Weekend mode!")),
                WorkflowStep("w9/20", "End if"),
            )),
        ),
        AutomationTemplate(
            "guest_wifi_card", "Guest Wi-Fi Card", "Sharing",
            "Standard scannable Wi-Fi QR + NFC WSC tag for guests",
            "Home",
            Payload.Wifi("GuestNetwork", "Welcome2026!", WifiSecurity.WPA, false),
        ),
        AutomationTemplate(
            "business_vcard", "Digital Business Card", "Sharing",
            "vCard 3.0 contact card ready for QR print or NFC tap",
            "Business",
            Payload.Contact("Alex Rivera", "+1-555-0199", "alex@tapforge.dev", "TapForge Labs", "https://tapforge.dev"),
        ),
        AutomationTemplate(
            "event_invite", "Conference Session Event", "Sharing",
            "iCalendar VEVENT QR/NFC card that adds directly to calendars",
            "Business",
            Payload.CalendarEvent("TapForge Demo", "Hall B, Booth 12", "20261228T100000", "20261228T110000", "NFC + QR Automation Showcase"),
        ),
        AutomationTemplate(
            "upi_checkout", "Quick UPI Payment Card", "Sharing",
            "Instant scan-to-pay UPI QR code card",
            "Business",
            Payload.PaymentUri("upi://pay", "merchant@upi", "TapForge Store", "199.00", "Card Order"),
        ),
        AutomationTemplate(
            "loop_blink", "3x Alert Blink & Buzz", "Utility",
            "Demonstrates Repeat N Times loop with flashlight & vibration",
            "Debug",
            Payload.Workflow("3x Alert Loop", listOf(
                WorkflowStep("w10/21", "Repeat N times", listOf("3")),
                WorkflowStep("w5/8", "Vibrate", listOf("90")),
                WorkflowStep("w8/4", "Delay", listOf("250")),
                WorkflowStep("w10/22", "End repeat"),
            )),
        ),
        AutomationTemplate(
            "open_spotify_car", "Open Music & Set Volume", "Media",
            "Opens Spotify deep link, sets media volume 85%, plays media",
            "Media",
            Payload.Workflow("Music Station", listOf(
                WorkflowStep("w5/3", "Set media volume", listOf("13")),
                WorkflowStep("w10/8", "Open deep link URI", listOf("spotify://")),
                WorkflowStep("w5/22", "Media play"),
            )),
        ),
    )
}
