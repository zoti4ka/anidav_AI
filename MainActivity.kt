package org.example.anubad

// SCAFFOLD — NOT compiled/tested here (no Android SDK, no AndroidX verified).
// Shows intended wiring with our verified core. Keep logic thin; do work off the UI thread.

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

// import org.example.ai.RemoteLlmEngine
// import org.example.roleplay.RoleplayEngine
// import org.example.roleplay.SampleCharacters

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // --- core wiring (illustrative; resolve on a background thread in real code) ---
        // val repo = SampleCharacters.repository()                 // character selection
        // val engine = RemoteLlmEngine.pollinations(               // free no-key OR own/strong engine
        //     transport = AndroidHttpTransport()
        // )
        // val selected = repo.select("dwarf-blacksmith")!!
        // val roleplay = RoleplayEngine(engine, selected, userName = "You")
        // roleplay.start()

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply { text = "Anubad_AI — choose a character" }
        val chat = TextView(this).apply { text = "" }
        val input = EditText(this).apply { hint = "Say something in-story…" }
        val send = Button(this).apply { text = "Send" }

        send.setOnClickListener {
            val text = input.text.toString()
            // val reply = roleplay.send(text).text   // run on background thread; update chat on main thread
            chat.append("\nYou: $text\n")
            // chat.append("${selected.name}: $reply\n")
            input.text.clear()
        }

        root.addView(title); root.addView(chat); root.addView(input); root.addView(send)
        setContentView(root)
    }
}
