package com.ultimatechess.bluetooth

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
        }
        val title = TextView(this).apply {
            text = "Bluetooth Chess"
            textSize = 28f
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "نسخة أولية — اختر طريقة اللعب"
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
        }
        val local = Button(this).apply {
            text = "لعب محلي على الهاتف"
            setOnClickListener { status.text = "سيتم تجهيز لوحة الشطرنج في المرحلة التالية." }
        }
        val host = Button(this).apply {
            text = "إنشاء مباراة Bluetooth"
            setOnClickListener { status.text = "ميزة الاستضافة قيد الإعداد؛ لم يتم الاتصال بعد." }
        }
        val join = Button(this).apply {
            text = "الانضمام لمباراة Bluetooth"
            setOnClickListener { status.text = "ميزة الانضمام قيد الإعداد؛ لم يتم الاتصال بعد." }
        }
        root.addView(title)
        root.addView(status)
        root.addView(local)
        root.addView(host)
        root.addView(join)
        setContentView(root)
    }
}
