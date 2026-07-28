package com.example.myapplication

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.textfield.TextInputEditText
import com.primetalker.app.R

object LanguagePickerDialog {

    fun show(

        context: Context,

        title: String,

        languages: List<String>,

        onSelected: (String) -> Unit

    ) {

        val dialog = BottomSheetDialog(context)

        val view = LayoutInflater

            .from(context)

            .inflate(
                R.layout.dialog_language_picker,
                null
            )

        dialog.setContentView(view)

        view.findViewById<TextView>(R.id.txtTitle).text = title

        val recycler =
            view.findViewById<RecyclerView>(R.id.recyclerLanguages)

        recycler.layoutManager =
            LinearLayoutManager(context)

        val adapter = LanguagePickerAdapter(
            languages
        ) {

            onSelected(it)

            dialog.dismiss()

        }

        recycler.adapter = adapter

        val search =
            view.findViewById<TextInputEditText>(R.id.edtSearch)

        search.addTextChangedListener(object : TextWatcher {

            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) {
            }

            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) {

                adapter.filter(
                    s.toString()
                )

            }

            override fun afterTextChanged(
                s: Editable?
            ) {
            }

        })

        dialog.show()

    }

}