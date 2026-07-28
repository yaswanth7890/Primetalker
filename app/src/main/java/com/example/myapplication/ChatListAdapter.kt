package com.example.myapplication
import com.primetalker.app.R

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.myapplication.db.ChatListItem

class ChatListAdapter(

    private val onClick: (String) -> Unit,
    private val onLongPress: (String) -> Unit
) : ListAdapter<ChatListItem, ChatListAdapter.VH>(DIFF) {
    init {
        setHasStableIds(true)
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<ChatListItem>() {
            override fun areItemsTheSame(a: ChatListItem, b: ChatListItem) =
                a.peerIdentity == b.peerIdentity

            override fun areContentsTheSame(a: ChatListItem, b: ChatListItem) =
                a == b
        }
    }

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val name: TextView = v.findViewById(R.id.tvPeer)
        val last: TextView = v.findViewById(R.id.tvLastMessage)
        val unread: TextView = v.findViewById(R.id.tvUnread)

        val avatar: ImageView = v.findViewById(R.id.imgAvatar)
        val time: TextView = v.findViewById(R.id.tvTime)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_chat_list, parent, false)
        return VH(v)
    }

    override fun getItemId(position: Int): Long {
        return getItem(position).peerIdentity.hashCode().toLong()
    }

    private fun formatTime(timestamp: Long): String {

        if (timestamp == 0L) return ""

        val now = System.currentTimeMillis()

        val todayStart = getStartOfDay(now)
        val yesterdayStart = todayStart - 24 * 60 * 60 * 1000

        return when {
            timestamp >= todayStart -> {
                // Today → show time
                android.text.format.DateFormat.format("hh:mm a", timestamp).toString()
            }

            timestamp >= yesterdayStart -> {
                // Yesterday
                "Yesterday"
            }

            else -> {
                java.text.DateFormat.getDateInstance(
                    java.text.DateFormat.SHORT
                ).format(java.util.Date(timestamp))
            }
        }
    }

    private fun getStartOfDay(time: Long): Long {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = time
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }


    override fun onBindViewHolder(h: VH, pos: Int) {
        val item = getItem(pos)

        h.name.text = PhoneUtils.getDisplayName(
            h.itemView.context,
            item.peerIdentity
        )
        h.last.text = item.lastMessage ?: ""

        if (item.unreadCount > 0) {
            h.unread.visibility = View.VISIBLE
            h.unread.text = item.unreadCount.toString()
        } else {
            h.unread.visibility = View.GONE
        }

        h.itemView.isEnabled = true

        h.itemView.setOnClickListener {

            if (!h.itemView.isEnabled) return@setOnClickListener

            h.itemView.isEnabled = false

            h.itemView.postDelayed({
                h.itemView.isEnabled = true
            }, 500)

            onClick(item.peerIdentity)
        }
        // Avatar (for now static)
        h.avatar.setImageResource(R.drawable.ic_user_placeholder)

        h.time.text = formatTime(item.lastTime)

        h.itemView.setOnLongClickListener {

            h.itemView.performHapticFeedback(
                android.view.HapticFeedbackConstants.LONG_PRESS
            )

            onLongPress(item.peerIdentity)

            true
        }
        h.avatar.setOnClickListener {

            val context = h.itemView.context
            val dialog = android.app.Dialog(context)

            dialog.setContentView(R.layout.dialog_image_preview)

            val img = dialog.findViewById<ImageView>(R.id.imgPreview)

            img.setImageResource(R.drawable.ic_user_placeholder)

            dialog.show()

            dialog.window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

    }

}
