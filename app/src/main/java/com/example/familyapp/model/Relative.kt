package com.example.familyapp.model

data class Relative(
    val id: String,
    val relation: String,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val notes: String = "",
    val visitCount: Int = 0,
    val lastVisitTime: Long = 0,
    val createTime: Long = System.currentTimeMillis()
) {
    fun hasLocation(): Boolean {
        return latitude != 0.0 && longitude != 0.0
    }
    
    fun distanceTo(lat: Double, lon: Double): Double {
        if (!hasLocation()) return Double.MAX_VALUE
        return com.example.familyapp.utils.RelativeManager.calculateDistance(latitude, longitude, lat, lon)
    }
    
    fun toJson(): org.json.JSONObject {
        return org.json.JSONObject().apply {
            put("id", id)
            put("relation", relation)
            put("name", name)
            put("phone", phone)
            put("address", address)
            put("latitude", latitude)
            put("longitude", longitude)
            put("notes", notes)
            put("visitCount", visitCount)
            put("lastVisitTime", lastVisitTime)
            put("createTime", createTime)
        }
    }
    
    companion object {
        fun fromJson(json: org.json.JSONObject): Relative {
            return Relative(
                id = json.getString("id"),
                relation = json.getString("relation"),
                name = json.getString("name"),
                phone = json.optString("phone", ""),
                address = json.optString("address", ""),
                latitude = json.optDouble("latitude", 0.0),
                longitude = json.optDouble("longitude", 0.0),
                notes = json.optString("notes", ""),
                visitCount = json.optInt("visitCount", 0),
                lastVisitTime = json.optLong("lastVisitTime", 0),
                createTime = json.optLong("createTime", System.currentTimeMillis())
            )
        }
    }
}
