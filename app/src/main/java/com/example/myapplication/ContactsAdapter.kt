package com.example.myapplication
import com.primetalker.app.R

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView


class ContactsAdapter(
    private var items: List<String>,
    private val onAudioClick: (String) -> Unit,
    private val onVideoClick: (String) -> Unit,
    private val onDeleteClick: (String) -> Unit,
    private val onItemClick: (String) -> Unit,
    private val showCallIcons: Boolean = true
) : RecyclerView.Adapter<ContactsAdapter.ContactViewHolder>() {


    inner class ContactViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val direction: ImageView = view.findViewById(R.id.imgCallDirection)
        val name: TextView = view.findViewById(R.id.contactName)
        val details: TextView = view.findViewById(R.id.contactDetails)
        val btnAudio: ImageView = view.findViewById(R.id.btnContactAudio)
        val btnVideo: ImageView = view.findViewById(R.id.btnContactVideo)

        val btnInvite: TextView = view.findViewById(R.id.btnInvite)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ContactViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_contact, parent, false)
        return ContactViewHolder(view)
    }



    override fun onBindViewHolder(holder: ContactViewHolder, position: Int) {
// ✅ RESET EVERYTHING (fix RecyclerView reuse bug)
        holder.name.setTypeface(null, android.graphics.Typeface.NORMAL)
        holder.name.setTextColor(android.graphics.Color.parseColor("#000000"))
        holder.name.textSize = 16f
        val item = items[position]

        if (item == "No calls yet" || item == "No contact found") {
            holder.name.text = item
            holder.name.setTextColor(android.graphics.Color.parseColor("#999999"))
            holder.name.textSize = 14f
            holder.name.setTypeface(null, android.graphics.Typeface.NORMAL) // ✅ RESET
            holder.details.visibility = View.GONE
            holder.direction.visibility = View.GONE
            holder.btnAudio.visibility = View.GONE
            holder.btnVideo.visibility = View.GONE

            return
        }

        val parts = item.split('|')

        if (parts.size == 3 && parts[2] == "contact") {
// 🔥 Highlight contact search results
            holder.name.setTextColor(android.graphics.Color.parseColor("#1976D2"))
            holder.details.setTextColor(android.graphics.Color.parseColor("#555555"))
            val name = parts[0]
            val number = parts[1]

            holder.name.text = name
            holder.name.setTypeface(null, android.graphics.Typeface.BOLD)
            holder.details.visibility = View.VISIBLE
            holder.details.text = number
            holder.direction.visibility = View.GONE

            val isRegistered =
                RegisteredUserCache.isRegistered(
                    holder.itemView.context,
                    number
                )

            if (showCallIcons) {

                if (isRegistered) {

                    holder.btnAudio.visibility = View.VISIBLE
                    holder.btnVideo.visibility = View.VISIBLE
                    holder.btnInvite.visibility = View.GONE

                } else {

                    holder.btnAudio.visibility = View.GONE
                    holder.btnVideo.visibility = View.GONE
                    holder.btnInvite.visibility = View.VISIBLE

                    holder.btnInvite.setOnClickListener {

                        InviteUtils.invite(
                            holder.itemView.context,
                            number
                        )

                    }

                }

            } else {

                holder.btnAudio.visibility = View.GONE
                holder.btnVideo.visibility = View.GONE

                if (isRegistered) {

                    holder.btnInvite.visibility = View.GONE

                } else {

                    holder.btnInvite.visibility = View.VISIBLE

                    holder.btnInvite.setOnClickListener {

                        InviteUtils.invite(
                            holder.itemView.context,
                            number
                        )

                    }

                }

            }

            if (showCallIcons && isRegistered) {

                holder.btnAudio.setOnClickListener {
                    onAudioClick(number)
                }

                holder.btnVideo.setOnClickListener {
                    onVideoClick(number)
                }

            }
            holder.itemView.setOnClickListener {
                onItemClick(number)
            }

            return
        }

        if (parts.size < 5) return

        val displayName = parts[0]
        val peer = parts[1]
        val totalCalls = parts[2]
        val time = parts[3]
        val direction = parts[4]

        holder.name.text = displayName
        holder.name.setTypeface(null, android.graphics.Typeface.BOLD)

        holder.details.visibility = View.VISIBLE
        holder.details.text =
            "${formatInternational(peer)}\n($totalCalls) • $time"
        holder.direction.visibility = View.VISIBLE

        if (direction == "outgoing") {
            holder.direction.setImageResource(android.R.drawable.arrow_up_float)
            holder.direction.setColorFilter(android.graphics.Color.parseColor("#4CAF50"))
        } else {
            holder.direction.setImageResource(android.R.drawable.arrow_down_float)
            holder.direction.setColorFilter(android.graphics.Color.parseColor("#F44336"))
        }

        holder.btnInvite.visibility = View.GONE

        holder.btnAudio.visibility = View.VISIBLE
        holder.btnVideo.visibility = View.VISIBLE

        holder.btnAudio.setOnClickListener {
            onAudioClick(peer)
        }

        holder.btnVideo.setOnClickListener {
            onVideoClick(peer)
        }


        holder.itemView.setOnLongClickListener {

            android.app.AlertDialog.Builder(holder.itemView.context)
                .setTitle("Delete call history")
                .setMessage("Delete all call history with +$peer?")
                .setPositiveButton("Delete") { _, _ ->
                    onDeleteClick(peer)
                }
                .setNegativeButton("Cancel", null)
                .show()

            true
        }

    }

    override fun getItemCount(): Int = items.size

    fun updateList(newList: List<String>) {
        items = newList
        notifyDataSetChanged()
    }

    private fun formatInternational(number: String): String {
        return try {
            val phoneUtil = com.google.i18n.phonenumbers.PhoneNumberUtil.getInstance()
            val parsed = phoneUtil.parse("+$number", null)
            phoneUtil.format(parsed, com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL)
        } catch (e: Exception) {
            "+$number"
        }
    }
}
