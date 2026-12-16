package com.example.irisapp

enum class CommandIntent {
    EMERGENCY, NAVIGATE, CURRENCY, READ_TEXT, SURROUNDINGS,
    HOME, FEATURES, SETTINGS, UNKNOWN
}

data class Command(val intent: CommandIntent, val arg: String? = null)

class CommandParser {

    // Words that carry no meaning for us and are removed first
    private val filler = listOf("hey iris", "iris", "please", "can you", "could you", "tell me")

    // Order = priority. Emergency is first so it always wins.
    private val rules: List<Pair<CommandIntent, List<String>>> = listOf(
        CommandIntent.EMERGENCY to listOf(
            "emergency", "help me", "sos", "i need help", "call caretaker",
            "call my caretaker", "emergency contact", "call for help"
        ),
        CommandIntent.NAVIGATE to listOf(
            "take me to", "navigate to", "directions to", "guide me to",
            "how do i get to", "navigation", "navigate"
        ),
        CommandIntent.SETTINGS to listOf("settings", "setting"),
        CommandIntent.FEATURES to listOf("features", "feature"),
        CommandIntent.CURRENCY to listOf(
            "currency", "note", "money", "rupee", "rupees", "cash", "how much"
        ),
        CommandIntent.READ_TEXT to listOf(
            "read", "text", "sign", "label", "document", "what does this say"
        ),
        CommandIntent.SURROUNDINGS to listOf(
            "in front", "describe", "around", "surroundings", "obstacle",
            "what is this", "what do you see", "path clear"
        ),
        CommandIntent.HOME to listOf("home")
    )

    fun parse(raw: String): Command {
        // 1. Clean: lowercase, keep only letters/numbers/spaces
        var t = " " + raw.lowercase().replace(Regex("[^a-z0-9 ]"), " ") + " "
        filler.forEach { t = t.replace(" $it ", " ") }
        t = t.trim().replace(Regex("\\s+"), " ")
        val padded = " $t "

        // 2. Score each intent by how many of its phrases appear
        var best = CommandIntent.UNKNOWN
        var bestScore = 0
        var trigger = ""
        for ((intent, phrases) in rules) {
            val hits = phrases.filter { padded.contains(" $it ") }
            if (hits.size > bestScore) {
                best = intent
                bestScore = hits.size
                trigger = hits.first()
            }
        }

        // 3. For navigation, grab the destination (everything after the trigger)
        val arg = if (best == CommandIntent.NAVIGATE) {
            t.substringAfter(trigger, "").trim().ifEmpty { null }
        } else null

        return Command(best, arg)
    }
}