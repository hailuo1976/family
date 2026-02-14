package com.example.familyapp.utils

import android.content.Context
import com.example.familyapp.model.Relative
import org.json.JSONArray

object RelativeManager {
    private const val PREFS_NAME = "family_relatives"
    private const val KEY_RELATIVES = "relatives_v2"
    
    fun getRelatives(context: Context): List<Relative> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_RELATIVES, "[]") ?: "[]"
        
        val list = mutableListOf<Relative>()
        try {
            val jsonArray = JSONArray(json)
            for (i in 0 until jsonArray.length()) {
                list.add(Relative.fromJson(jsonArray.getJSONObject(i)))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }
    
    fun saveRelatives(context: Context, relatives: List<Relative>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonArray = JSONArray()
        for (relative in relatives) {
            jsonArray.put(relative.toJson())
        }
        prefs.edit().putString(KEY_RELATIVES, jsonArray.toString()).apply()
    }
    
    fun addRelative(context: Context, relative: Relative) {
        val relatives = getRelatives(context).toMutableList()
        relatives.add(relative)
        saveRelatives(context, relatives)
    }
    
    fun updateRelative(context: Context, relative: Relative) {
        val relatives = getRelatives(context).toMutableList()
        val index = relatives.indexOfFirst { it.id == relative.id }
        if (index >= 0) {
            relatives[index] = relative
            saveRelatives(context, relatives)
        }
    }
    
    fun deleteRelative(context: Context, relativeId: String) {
        val relatives = getRelatives(context).toMutableList()
        relatives.removeAll { it.id == relativeId }
        saveRelatives(context, relatives)
    }
    
    fun getRelativeById(context: Context, id: String): Relative? {
        return getRelatives(context).find { it.id == id }
    }
    
    fun incrementVisitCount(context: Context, relativeId: String) {
        val relatives = getRelatives(context).toMutableList()
        val index = relatives.indexOfFirst { it.id == relativeId }
        if (index >= 0) {
            val relative = relatives[index]
            relatives[index] = relative.copy(
                visitCount = relative.visitCount + 1,
                lastVisitTime = System.currentTimeMillis()
            )
            saveRelatives(context, relatives)
        }
    }
    
    fun findNearbyRelatives(context: Context, latitude: Double, longitude: Double, maxDistanceMeters: Double = 100.0): List<Relative> {
        return getRelatives(context).filter { relative ->
            relative.hasLocation() && relative.distanceTo(latitude, longitude) <= maxDistanceMeters
        }
    }
    
    fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val results = FloatArray(1)
        android.location.Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0].toDouble()
    }
}
