package com.hari.safina.activities

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.hari.safina.R
import com.hari.safina.adapters.TrustedContactsAdapter
import com.hari.safina.data.AppPreferences
import com.hari.safina.data.Contact

class SettingsActivity : AppCompatActivity() {

    private lateinit var contactsAdapter: TrustedContactsAdapter
    private lateinit var trustedContacts: MutableList<Contact>

    private val pickContactLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                processContact(result.data?.data)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        trustedContacts = AppPreferences.trustedContacts.toMutableList()

        setupRecyclerView()
        setupButtons()
    }

    private fun setupRecyclerView() {
        val recyclerView = findViewById<RecyclerView>(R.id.settings_contacts_recycler_view)
        recyclerView.layoutManager = LinearLayoutManager(this)
        contactsAdapter = TrustedContactsAdapter(trustedContacts) { contact ->
            trustedContacts.remove(contact)
            AppPreferences.trustedContacts = trustedContacts
            contactsAdapter.notifyDataSetChanged()
            Toast.makeText(this, "Contact removed", Toast.LENGTH_SHORT).show()
        }
        recyclerView.adapter = contactsAdapter
    }

    private fun setupButtons() {
        findViewById<Button>(R.id.settings_add_contact_button).setOnClickListener {
            pickContactLauncher.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
        }

        findViewById<Button>(R.id.save_new_pin_button).setOnClickListener {
            changePin()
        }
    }

    private fun changePin() {
        val oldPinEditText = findViewById<EditText>(R.id.old_pin_edit_text)
        val newPinEditText = findViewById<EditText>(R.id.new_pin_edit_text)
        val oldPin = oldPinEditText.text.toString()
        val newPin = newPinEditText.text.toString()
        val savedPin = AppPreferences.pin

        if (oldPin != savedPin) {
            Toast.makeText(this, "Old PIN is incorrect.", Toast.LENGTH_SHORT).show()
            return
        }

        if (newPin.length != 4) {
            Toast.makeText(this, "New PIN must be 4 digits.", Toast.LENGTH_SHORT).show()
            return
        }

        AppPreferences.pin = newPin
        Toast.makeText(this, "PIN updated successfully!", Toast.LENGTH_SHORT).show()
        oldPinEditText.text.clear()
        newPinEditText.text.clear()
    }

    private fun processContact(contactUri: Uri?) {
        contactUri?.let {
            val cursor = contentResolver.query(it, null, null, null, null)
            cursor?.use { c ->
                if (c.moveToFirst()) {
                    val nameIndex = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numberIndex = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                    val name = if (nameIndex != -1) c.getString(nameIndex) else "Unknown"
                    val number = if (numberIndex != -1) c.getString(numberIndex) else "No Number"

                    val newContact = Contact(name, number.replace("\\s|-".toRegex(), ""))

                    // THIS IS THE FIX: Explicitly define the type of 'contact'
                    if (trustedContacts.none { contact: Contact -> contact.phoneNumber == newContact.phoneNumber }) {
                        trustedContacts.add(newContact)
                        AppPreferences.trustedContacts = trustedContacts // Save the new list
                        contactsAdapter.notifyItemInserted(trustedContacts.size - 1)
                    } else {
                        Toast.makeText(this, "Contact already added.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}