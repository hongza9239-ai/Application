package com.example.application

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val vm: StoreViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 && !Notify.canPost(this)) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
                .launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        Notify.schedule(this)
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
        Notify.clear(this)
    }
}
