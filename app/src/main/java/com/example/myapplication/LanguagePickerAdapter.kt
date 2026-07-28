package com.example.myapplication

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class LanguagePickerAdapter(

    private val allLanguages: List<String>,
    private val onClick: (String) -> Unit

) : RecyclerView.Adapter<LanguagePickerAdapter.Holder>() {

    private val filtered = allLanguages.toMutableList()

    class Holder(v: View) : RecyclerView.ViewHolder(v) {

        val text: TextView = v.findViewById(android.R.id.text1)

    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): Holder {

        val view = LayoutInflater.from(parent.context)

            .inflate(
                android.R.layout.simple_list_item_1,
                parent,
                false
            )

        return Holder(view)

    }

    override fun getItemCount() = filtered.size

    override fun onBindViewHolder(
        holder: Holder,
        position: Int
    ) {

        holder.text.text = filtered[position]

        holder.itemView.setOnClickListener {

            onClick(filtered[position])

        }

    }

    fun filter(query: String) {

        filtered.clear()

        if (query.isBlank()) {

            filtered.addAll(allLanguages)

        } else {

            filtered.addAll(

                allLanguages.filter {

                    it.contains(
                        query,
                        true
                    )

                }

            )

        }

        notifyDataSetChanged()

    }

}