package app.jarvis

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.view.Gravity
import android.widget.TextView
import kotlin.concurrent.thread

/** Resolves a named contact locally, then opens Android's user-confirmed dialler or SMS composer. */
class ContactActionActivity : Activity() {
    companion object {
        const val EXTRA_MODE = "contact_action_mode"
        const val EXTRA_NAME = "contact_action_name"
        const val EXTRA_MESSAGE = "contact_action_message"
        private const val REQUEST_CONTACTS = 7301
    }
    private data class NumberChoice(val contactId: Long, val name: String, val number: String, val label: String)
    private lateinit var status: TextView
    private var mode = "call"
    private var requestedName = ""
    private var message = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getStringExtra(EXTRA_MODE).orEmpty()
        requestedName = intent.getStringExtra(EXTRA_NAME).orEmpty().trim()
        message = intent.getStringExtra(EXTRA_MESSAGE).orEmpty()
        status = TextView(this).apply {
            text = "Looking for $requestedName in your contacts…"
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        setContentView(status)
        if (requestedName.isBlank() || (mode != "call" && mode != "message")) {
            finishWith("I could not understand the contact request.")
            return
        }
        checkPermission()
    }

    private fun checkPermission() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            resolveContact()
        } else if (shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)) {
            AlertDialog.Builder(this)
                .setTitle("Allow contact lookup?")
                .setMessage("VELOCITY needs contact access only to find the person you just named. Contact details stay on this device.")
                .setNegativeButton("Cancel") { _, _ -> finish() }
                .setPositiveButton("Continue") { _, _ -> requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQUEST_CONTACTS) }
                .show()
        } else requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQUEST_CONTACTS)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CONTACTS) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) resolveContact()
        else finishWith("Contact access was not granted, so I did not open a call or message.")
    }

    private fun resolveContact() {
        status.text = "Searching contacts…"
        thread {
            val found = runCatching {
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.TYPE,
                    ContactsContract.CommonDataKinds.Phone.LABEL
                )
                val rows = mutableListOf<NumberChoice>()
                contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                    arrayOf("%$requestedName%"),
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numberCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val typeCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
                    val labelCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LABEL)
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(nameCol).orEmpty()
                        val number = cursor.getString(numberCol).orEmpty().trim()
                        if (number.isBlank()) continue
                        val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(resources, cursor.getInt(typeCol), cursor.getString(labelCol)).toString()
                        rows += NumberChoice(cursor.getLong(idCol), name, number, label)
                    }
                }
                val key = normalizeContactName(requestedName)
                val exact = rows.filter { normalizeContactName(it.name) == key }
                val candidates = if (exact.isNotEmpty()) exact else rows.filter { normalizeContactName(it.name).contains(key) }
                candidates.distinctBy { it.contactId to it.number }
            }.getOrElse {
                runOnUiThread { finishWith("I could not read the contacts on this phone.") }
                return@thread
            }
            runOnUiThread { showMatches(found) }
        }
    }

    private fun normalizeContactName(value: String): String =
        value.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun showMatches(matches: List<NumberChoice>) {
        if (matches.isEmpty()) {
            finishWith("I could not find $requestedName in your contacts.")
            return
        }
        val people = matches.groupBy { it.contactId }
        if (people.size > 1) {
            val entries = people.values.map { it.first() }
            AlertDialog.Builder(this)
                .setTitle("Which $requestedName?")
                .setItems(entries.map { it.name }.toTypedArray()) { _, which -> showNumbers(people[entries[which].contactId].orEmpty()) }
                .setOnCancelListener { finish() }
                .show()
        } else showNumbers(matches)
    }

    private fun showNumbers(numbers: List<NumberChoice>) {
        val unique = numbers.distinctBy { it.number }
        if (unique.isEmpty()) {
            finishWith("That contact has no saved phone number.")
            return
        }
        if (unique.size == 1) {
            confirmAndOpen(unique.single())
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Which number for " + unique.first().name + "?")
            .setItems(unique.map { it.label + ": " + it.number }.toTypedArray()) { _, which -> confirmAndOpen(unique[which]) }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun confirmAndOpen(choice: NumberChoice) {
        AlertDialog.Builder(this)
            .setTitle(if (mode == "call") "Call " + choice.name + "?" else "Prepare message for " + choice.name + "?")
            .setMessage(choice.label + ": " + choice.number)
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setPositiveButton(if (mode == "call") "Open dialler" else "Open message") { _, _ -> openNativeComposer(choice) }
            .show()
    }

    private fun openNativeComposer(choice: NumberChoice) {
        try {
            val target = if (mode == "call") Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", choice.number, null))
            else Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", choice.number, null)).putExtra("sms_body", message)
            startActivity(target)
        } catch (_: ActivityNotFoundException) {
            finishWith(if (mode == "call") "No dialler app is available." else "No SMS app is available.")
            return
        }
        finish()
    }

    private fun finishWith(text: String) {
        status.text = text
        status.postDelayed({ finish() }, 1800)
    }
}
