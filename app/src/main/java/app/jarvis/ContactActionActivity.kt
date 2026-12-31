package app.jarvis

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telephony.SmsManager
import android.view.Gravity
import android.view.View
import android.widget.TextView
import kotlin.concurrent.thread

/** Resolves a requested recipient locally and performs only the explicitly requested phone action. */
class ContactActionActivity : Activity() {
    companion object {
        const val EXTRA_MODE = "contact_action_mode"
        const val EXTRA_NAME = "contact_action_name"
        const val EXTRA_NUMBER = "contact_action_number"
        const val EXTRA_MESSAGE = "contact_action_message"
        private const val REQUEST_CONTACTS = 7301
        private const val REQUEST_PHONE = 7302
        private const val REQUEST_SMS = 7303
    }

    private data class NumberChoice(val contactId: Long, val name: String, val number: String, val label: String)
    private lateinit var status: TextView
    private var mode = "call"
    private var requestedName = ""
    private var requestedNumber = ""
    private var message = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getStringExtra(EXTRA_MODE).orEmpty()
        requestedName = intent.getStringExtra(EXTRA_NAME).orEmpty().trim()
        requestedNumber = intent.getStringExtra(EXTRA_NUMBER).orEmpty().trim()
        message = intent.getStringExtra(EXTRA_MESSAGE).orEmpty()
        status = TextView(this).apply {
            text = "Resolving recipient…"
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        status.visibility = View.GONE
        setContentView(status)
        if (mode !in setOf("call", "message") ||
            (requestedName.isBlank() && requestedNumber.isBlank()) ||
            (mode == "message" && (message.isBlank() || message.length > 1_000))
        ) {
            finishWith("I could not understand the phone request.")
            return
        }
        if (requestedNumber.isNotBlank()) {
            val digits = requestedNumber.count(Char::isDigit)
            if (digits !in 7..15 || requestedNumber.any { !(it.isDigit() || it == '+' || it in " ()-") }) {
                finishWith("That phone number is not valid.")
            } else execute(NumberChoice(-1, requestedNumber, requestedNumber, "Number"))
        } else checkContactsPermission()
    }

    private fun checkContactsPermission() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            resolveContact()
        } else {
            if (shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)) {
                AlertDialog.Builder(this)
                    .setTitle("Allow contact lookup?")
                    .setMessage("VELOCITY needs contact access to find the person you named. Contact details stay on this device.")
                    .setNegativeButton("Cancel") { _, _ -> finish() }
                    .setPositiveButton("Continue") { _, _ -> requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQUEST_CONTACTS) }
                    .show()
            } else requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQUEST_CONTACTS)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        when (requestCode) {
            REQUEST_CONTACTS -> if (granted) resolveContact() else finishWith("Contact access was not granted. No call or message was made.")
            REQUEST_PHONE -> if (granted) pendingChoice?.let(::placeCall) else finishWith("Phone permission was not granted. I did not place the call.")
            REQUEST_SMS -> if (granted) pendingChoice?.let(::confirmAndSend) else finishWith("SMS permission was not granted. I did not send the message.")
        }
    }

    private var pendingChoice: NumberChoice? = null
    private fun resolveContact() {
        status.text = "Searching contacts…"
        thread {
            val found = runCatching {
                val projection = arrayOf(
                    android.provider.ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
                    android.provider.ContactsContract.CommonDataKinds.Phone.TYPE,
                    android.provider.ContactsContract.CommonDataKinds.Phone.LABEL
                )
                val rows = mutableListOf<NumberChoice>()
                contentResolver.query(
                    android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(android.provider.ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numberCol = cursor.getColumnIndexOrThrow(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val typeCol = cursor.getColumnIndexOrThrow(android.provider.ContactsContract.CommonDataKinds.Phone.TYPE)
                    val labelCol = cursor.getColumnIndexOrThrow(android.provider.ContactsContract.CommonDataKinds.Phone.LABEL)
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(nameCol).orEmpty()
                        val number = cursor.getString(numberCol).orEmpty().trim()
                        if (number.isBlank()) continue
                        val label = android.provider.ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                            resources, cursor.getInt(typeCol), cursor.getString(labelCol)
                        ).toString()
                        rows += NumberChoice(cursor.getLong(idCol), name, number, label)
                    }
                }
                val key = normalizeContactName(requestedName)
                val people = rows.distinctBy { it.contactId }.map { person ->
                    Triple(person.contactId, person.name, contactNameDistance(key, person.name))
                }
                val exact = people.filter { it.third == 0 }
                val close = people.filter { it.third in 1..2 && key.length >= 5 }
                val candidates = if (exact.isNotEmpty()) exact + close else close
                val ids = candidates.map { it.first }.toSet()
                val matches = rows.filter { it.contactId in ids }.distinctBy { it.contactId to it.number }
                matches to (exact.isEmpty() || close.isNotEmpty())
            }.getOrElse {
                runOnUiThread { finishWith("I could not read contacts on this phone.") }
                return@thread
            }
            runOnUiThread { showMatches(found.first, found.second) }
        }
    }

    private fun normalizeContactName(value: String): String =
        value.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /**
     * Small edit-distance matching is used only to offer a confirmation choice, never to
     * silently place a call or send a message. It catches near-homophones such as
     * "Prishaa" and "Trisha" when speech recognition returns the wrong one.
     */
    private fun contactNameDistance(requested: String, contactName: String): Int {
        if (requested.isBlank()) return Int.MAX_VALUE
        val candidate = normalizeContactName(contactName)
        if (candidate == requested) return 0
        val tokens = candidate.split(' ').filter { it.isNotBlank() }
        val distances = tokens.map { editDistance(requested, it) }.toMutableList()
        distances += editDistance(requested, candidate)
        return distances.minOrNull() ?: Int.MAX_VALUE
    }

    private fun editDistance(left: String, right: String): Int {
        if (left == right) return 0
        if (left.isEmpty()) return right.length
        if (right.isEmpty()) return left.length
        var previous = IntArray(right.length + 1) { it }
        for (i in left.indices) {
            val current = IntArray(right.length + 1)
            current[0] = i + 1
            for (j in right.indices) {
                val substitution = previous[j] + if (left[i] == right[j]) 0 else 1
                current[j + 1] = minOf(current[j] + 1, previous[j + 1] + 1, substitution)
            }
            previous = current
        }
        return previous[right.length]
    }

    private fun showMatches(matches: List<NumberChoice>, requireConfirmation: Boolean) {
        if (matches.isEmpty()) {
            finishWith("I could not confidently match $requestedName. No phone action was made.")
            return
        }
        val people = matches.groupBy { it.contactId }
        if (requireConfirmation || people.size > 1) {
            val entries = people.values.map { it.first() }
            AlertDialog.Builder(this)
                .setTitle("Confirm the contact you meant")
                .setMessage("I heard \"$requestedName\". Choose the correct saved contact.")
                .setItems(entries.map { it.name }.toTypedArray()) { _, which ->
                    showNumbers(people[entries[which].contactId].orEmpty())
                }
                .setOnCancelListener { finish() }
                .show()
        } else showNumbers(matches)
    }

    private fun showNumbers(numbers: List<NumberChoice>) {
        val unique = numbers.distinctBy { it.number }
        if (unique.isEmpty()) {
            finishWith("That contact has no saved phone number.")
        } else if (unique.size == 1) execute(unique.single())
        else AlertDialog.Builder(this)
            .setTitle("Which number for " + unique.first().name + "?")
            .setItems(unique.map { it.label + ": " + it.number }.toTypedArray()) { _, which -> execute(unique[which]) }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun execute(choice: NumberChoice) {
        pendingChoice = choice
        if (mode == "call") {
            if (checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) placeCall(choice)
            else requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), REQUEST_PHONE)
        } else {
            if (checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) confirmAndSend(choice)
            else requestPermissions(arrayOf(Manifest.permission.SEND_SMS), REQUEST_SMS)
        }
    }

    private fun placeCall(choice: NumberChoice) {
        try {
            startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", choice.number, null)))
            finish()
        } catch (_: SecurityException) {
            finishWith("Android did not allow the call. Check Phone permission.")
        } catch (_: Exception) {
            finishWith("I could not place the call.")
        }
    }

    private fun confirmAndSend(choice: NumberChoice) {
        AlertDialog.Builder(this)
            .setTitle("Send this message to ${choice.name}?")
            .setMessage("To: ${choice.number}\n\n$message")
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setPositiveButton("Send") { _, _ -> sendMessage(choice) }
            .setOnCancelListener { finish() }
            .show()
    }

    @Suppress("DEPRECATION")
    private fun sendMessage(choice: NumberChoice) {
        try {
            val manager = getSystemService(SmsManager::class.java) ?: SmsManager.getDefault()
            val parts = manager.divideMessage(message)
            if (parts.size <= 1) manager.sendTextMessage(choice.number, null, message, null, null)
            else manager.sendMultipartTextMessage(choice.number, null, parts, null, null)
            finishWith("Message handed to Android's SMS service.")
        } catch (_: SecurityException) {
            finishWith("Android did not allow SMS sending. Check SMS permission.")
        } catch (_: Exception) {
            finishWith("I could not send the SMS.")
        }
    }

    private fun finishWith(text: String) {
        status.text = text
        status.visibility = View.VISIBLE
        status.postDelayed({ finish() }, 1_800)
    }
}
