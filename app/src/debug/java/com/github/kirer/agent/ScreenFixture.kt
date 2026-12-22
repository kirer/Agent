package com.github.kirer.agent

import android.app.Presentation
import android.content.Context
import android.view.Display
import android.os.Bundle
import android.widget.*

class ScreenFixture(context: Context, display: Display) : Presentation(context, display) {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val search = EditText(context).apply { hint = "搜索"; id = android.R.id.edit }
        val result = TextView(context).apply { text = "首页" }
        setContentView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(search)
            addView(Button(context).apply {
                text = "搜索"
                setOnClickListener { result.text = "测试结果 " + search.text }
            })
            addView(result)
        })
    }
}
