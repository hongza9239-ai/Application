package com.example.application

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val vm: StoreViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                StoreRoot(vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // กลับมาจากหน้ายืนยันติดตั้ง/หน้าตั้งค่า → เช็กสถานะแอปที่ติดตั้งใหม่
        vm.refreshInstalled()
        vm.resumeTick++
    }
}
