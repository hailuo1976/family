package com.example.familyapp.utils

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.Manifest

object LocationManager {
    private var currentLatitude: Double = 0.0
    private var currentLongitude: Double = 0.0
    private var lastUpdateTime: Long = 0
    
    fun getCurrentLocation(context: Context): Pair<Double, Double> {
        // 如果位置是最近5秒内更新的，直接返回
        if (System.currentTimeMillis() - lastUpdateTime < 5000 && currentLatitude != 0.0) {
            return Pair(currentLatitude, currentLongitude)
        }
        
        // 否则重新获取
        refreshLocation(context)
        return Pair(currentLatitude, currentLongitude)
    }
    
    fun updateLocation(lat: Double, lon: Double) {
        currentLatitude = lat
        currentLongitude = lon
        lastUpdateTime = System.currentTimeMillis()
    }
    
    private fun refreshLocation(context: Context) {
        try {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) 
                != PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
                return
            }
            
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            var bestLocation: Location? = null
            
            val providers = locationManager.getProviders(true)
            for (provider in providers) {
                @Suppress("DEPRECATION")
                val location = locationManager.getLastKnownLocation(provider)
                if (location != null) {
                    if (bestLocation == null || location.accuracy < bestLocation.accuracy) {
                        bestLocation = location
                    }
                }
            }
            
            if (bestLocation != null) {
                currentLatitude = bestLocation.latitude
                currentLongitude = bestLocation.longitude
                lastUpdateTime = System.currentTimeMillis()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    fun hasLocation(): Boolean {
        return currentLatitude != 0.0 && currentLongitude != 0.0
    }
}
