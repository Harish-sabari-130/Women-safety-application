package com.hari.safina.fragments

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.hari.safina.R
import com.hari.safina.adapters.TrustedContactsAdapter
import com.hari.safina.data.AppPreferences
import com.hari.safina.data.Contact

class TrustedContactsFragment : Fragment() {

    private lateinit var addContactButton: Button
    private lateinit var nextButton: Button
    private lateinit var contactsAdapter: TrustedContactsAdapter
    private val trustedContacts = mutableListOf<Contact>()
    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyView: TextView

    private val requestCriticalPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val allGranted = permissions.entries.all { it.value }
            if (allGranted) {
                Toast.makeText(requireContext(), "Critical permissions granted!", Toast.LENGTH_SHORT).show()
                enableButtons()
                checkLocationService()
            } else {
                Toast.makeText(requireContext(), "This app requires Location, SMS, and Contacts permissions to function.", Toast.LENGTH_LONG).show()
            }
        }

    private val pickContactLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                processContact(result.data?.data)
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_trusted_contacts, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        addContactButton = view.findViewById(R.id.add_contact_button)
        nextButton = view.findViewById(R.id.next_button)
        recyclerView = view.findViewById(R.id.contacts_recycler_view)
        emptyView = view.findViewById(R.id.empty_view_text)

        setupRecyclerView()
        checkAndRequestCriticalPermissions()

        addContactButton.setOnClickListener {
            pickContactLauncher.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
        }

        nextButton.setOnClickListener {
            if (trustedContacts.isEmpty()) {
                Toast.makeText(requireContext(), "Please add at least one emergency contact.", Toast.LENGTH_SHORT).show()
            } else {
                AppPreferences.trustedContacts = trustedContacts
                parentFragmentManager.beginTransaction()
                    .replace(R.id.onboarding_fragment_container, PinSetupFragment())
                    .addToBackStack(null)
                    .commit()
            }
        }
        updateEmptyView() // Initial check
    }

    private fun updateEmptyView() {
        if (trustedContacts.isEmpty()) {
            recyclerView.visibility = View.GONE
            emptyView.visibility = View.VISIBLE
        } else {
            recyclerView.visibility = View.VISIBLE
            emptyView.visibility = View.GONE
        }
    }

    private fun setupRecyclerView() {
        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        contactsAdapter = TrustedContactsAdapter(trustedContacts) { contact ->
            trustedContacts.remove(contact)
            AppPreferences.trustedContacts = trustedContacts
            contactsAdapter.notifyDataSetChanged()
            updateEmptyView() // Update UI after removing a contact
        }
        recyclerView.adapter = contactsAdapter
    }

    private fun processContact(contactUri: Uri?) {
        contactUri?.let {
            val cursor = requireActivity().contentResolver.query(it, null, null, null, null)
            cursor?.use { c ->
                if (c.moveToFirst()) {
                    val nameIndex = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numberIndex = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                    val name = if (nameIndex != -1) c.getString(nameIndex) else "Unknown"
                    val number = if (numberIndex != -1) c.getString(numberIndex) else "No Number"

                    val newContact = Contact(name, number.replace("\\s|-".toRegex(), ""))
                    if (trustedContacts.none { contact: Contact -> contact.phoneNumber == newContact.phoneNumber }) {
                        trustedContacts.add(newContact)
                        AppPreferences.trustedContacts = trustedContacts
                        contactsAdapter.notifyItemInserted(trustedContacts.size - 1)
                        updateEmptyView() // Update UI after adding a contact
                    } else {
                        Toast.makeText(requireContext(), "Contact already added.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun checkAndRequestCriticalPermissions() {
        val requiredPermissions = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE
        )

        val permissionsToRequest = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(requireContext(), it) != PackageManager.PERMISSION_GRANTED
        }

        if (permissionsToRequest.isNotEmpty()) {
            disableButtons()
            requestCriticalPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            enableButtons()
            checkLocationService()
        }
    }

    private fun checkLocationService() {
        context?.let {
            val locationManager = it.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                Toast.makeText(it, "Please enable Location Services for the app to work.", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
        }
    }

    private fun enableButtons() {
        addContactButton.isEnabled = true
        nextButton.isEnabled = true
    }

    private fun disableButtons() {
        addContactButton.isEnabled = false
        nextButton.isEnabled = false
    }
}