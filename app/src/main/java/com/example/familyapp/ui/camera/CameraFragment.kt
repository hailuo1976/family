package com.example.familyapp.ui.camera

import android.Manifest
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.familyapp.R
import com.google.android.material.floatingactionbutton.FloatingActionButton
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

data class PhotoLocation(
    val id: String,
    val fileName: String,
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val timestamp: Long,
    val relativeRelation: String = "",
    val relativeName: String = "",
    val relativeId: String = "",
    val photoUri: String = ""
)

class CameraFragment : Fragment() {

    private var photoUri: Uri? = null
    private var currentLatitude: Double = 0.0
    private var currentLongitude: Double = 0.0
    private var currentRelativeRelation: String = ""
    private var currentRelativeName: String = ""
    private var currentRelativeId: String = ""
    private lateinit var tvLocationInfo: TextView
    private lateinit var tvRelativeInfo: TextView
    private lateinit var locationManager: LocationManager
    private lateinit var prefs: android.content.SharedPreferences

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locationGranted) {
            getCurrentLocation()
        }
    }

    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            savePhotoLocation()
            Toast.makeText(
                requireContext(),
                "照片已保存！\n位置: ${if (currentLatitude != 0.0) "已记录" else "未获取"}\n亲戚: ${if (currentRelativeName.isNotEmpty()) currentRelativeName else "未选择"}",
                Toast.LENGTH_LONG
            ).show()
            updateInfo()
            currentRelativeRelation = ""
            currentRelativeName = ""
        } else {
            Toast.makeText(requireContext(), "拍照已取消", Toast.LENGTH_SHORT).show()
        }
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            checkLocationPermissionAndOpenCamera()
        } else {
            Toast.makeText(requireContext(), "需要相机权限才能拍照", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val root = inflater.inflate(R.layout.fragment_camera, container, false)
        
        prefs = requireContext().getSharedPreferences("family_photos", Context.MODE_PRIVATE)
        locationManager = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        
        tvLocationInfo = root.findViewById(R.id.tv_location_info)
        tvRelativeInfo = root.findViewById(R.id.tv_relative_info)
        val btnCapture = root.findViewById<FloatingActionButton>(R.id.btn_capture)
        val btnSelectRelative = root.findViewById<TextView>(R.id.btn_select_relative)
        
        btnCapture.setOnClickListener {
            checkCameraPermission()
        }
        
        btnSelectRelative.setOnClickListener {
            showRelativeSelectionDialog()
        }
        
        updateInfo()
        return root
    }

    override fun onResume() {
        super.onResume()
        checkLocationPermission()
        updateInfo()
    }

    private fun checkLocationPermission() {
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            getCurrentLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun getCurrentLocation() {
        try {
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
                updateInfo()
            } else {
                currentLatitude = 0.0
                currentLongitude = 0.0
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    private fun showRelativeSelectionDialog() {
        val relatives = com.example.familyapp.utils.RelativeManager.getRelatives(requireContext())
        
        if (relatives.isEmpty()) {
            AlertDialog.Builder(requireContext())
                .setTitle("选择亲戚")
                .setMessage("暂无亲戚记录\n请先在\"关系网络\"页面添加亲戚")
                .setPositiveButton("确定", null)
                .show()
            return
        }
        
        val options = relatives.map { "${it.relation} - ${it.name}" }.toTypedArray()
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择要拜访的亲戚")
            .setItems(options) { dialog, which ->
                val selected = relatives[which]
                currentRelativeRelation = selected.relation
                currentRelativeName = selected.name
                currentRelativeId = selected.id
                updateInfo()
                Toast.makeText(requireContext(), "已选择: ${selected.relation} - ${selected.name}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            checkLocationPermissionAndOpenCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun checkLocationPermissionAndOpenCamera() {
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            getCurrentLocation()
            openCamera()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            openCamera()
        }
    }

    private fun openCamera() {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
        val fileName = "FAMILY_$timeStamp"

        val contentValues = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$fileName.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FamilyApp")
            }
        }

        val contentResolver = requireContext().contentResolver
        photoUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)

        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, photoUri)
        }

        try {
            cameraLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "无法打开相机: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun savePhotoLocation() {
        val photoLocations = loadPhotoLocations()
        
        val id = UUID.randomUUID().toString()
        val fileName = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
        val timestamp = System.currentTimeMillis()
        
        val photoUriStr = photoUri?.toString() ?: ""
        
        val photoLocation = PhotoLocation(
            id = id,
            fileName = "FAMILY_$fileName.jpg",
            latitude = currentLatitude,
            longitude = currentLongitude,
            address = "拜年地点",
            timestamp = timestamp,
            relativeRelation = currentRelativeRelation,
            relativeName = currentRelativeName,
            relativeId = currentRelativeId,
            photoUri = photoUriStr
        )
        
        photoLocations.add(photoLocation)
        savePhotoLocations(photoLocations)
        
        // 更新亲戚的位置和拜访次数
        if (currentRelativeId.isNotEmpty() && currentLatitude != 0.0 && currentLongitude != 0.0) {
            updateRelativeLocation(currentRelativeId, currentLatitude, currentLongitude)
        }
    }
    
    private fun updateRelativeLocation(relativeId: String, latitude: Double, longitude: Double) {
        val relative = com.example.familyapp.utils.RelativeManager.getRelativeById(requireContext(), relativeId)
        if (relative != null) {
            val updatedRelative = relative.copy(
                latitude = latitude,
                longitude = longitude,
                visitCount = relative.visitCount + 1,
                lastVisitTime = System.currentTimeMillis()
            )
            com.example.familyapp.utils.RelativeManager.updateRelative(requireContext(), updatedRelative)
        }
    }

    private fun loadPhotoLocations(): MutableList<PhotoLocation> {
        val list = mutableListOf<PhotoLocation>()
        val json = prefs.getString("photo_locations", "[]")
        try {
            val jsonArray = JSONArray(json)
            for (i in 0 until jsonArray.length()) {
                val jsonObject = jsonArray.getJSONObject(i)
                val photoLocation = PhotoLocation(
                    id = jsonObject.getString("id"),
                    fileName = jsonObject.getString("fileName"),
                    latitude = jsonObject.getDouble("latitude"),
                    longitude = jsonObject.getDouble("longitude"),
                    address = jsonObject.getString("address"),
                    timestamp = jsonObject.getLong("timestamp"),
                    relativeRelation = jsonObject.optString("relativeRelation", ""),
                    relativeName = jsonObject.optString("relativeName", ""),
                    relativeId = jsonObject.optString("relativeId", ""),
                    photoUri = jsonObject.optString("photoUri", "")
                )
                list.add(photoLocation)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    private fun savePhotoLocations(list: List<PhotoLocation>) {
        val jsonArray = JSONArray()
        for (photoLocation in list) {
            val jsonObject = JSONObject()
            jsonObject.put("id", photoLocation.id)
            jsonObject.put("fileName", photoLocation.fileName)
            jsonObject.put("latitude", photoLocation.latitude)
            jsonObject.put("longitude", photoLocation.longitude)
            jsonObject.put("address", photoLocation.address)
            jsonObject.put("timestamp", photoLocation.timestamp)
            jsonObject.put("relativeRelation", photoLocation.relativeRelation)
            jsonObject.put("relativeName", photoLocation.relativeName)
            jsonObject.put("relativeId", photoLocation.relativeId)
            jsonObject.put("photoUri", photoLocation.photoUri)
            jsonArray.put(jsonObject)
        }
        prefs.edit().putString("photo_locations", jsonArray.toString()).apply()
    }

    private fun updateInfo() {
        val photoLocations = loadPhotoLocations()
        val locationText = if (currentLatitude != 0.0 && currentLongitude != 0.0) {
            "📍 当前位置: ${String.format("%.4f", currentLatitude)}, ${String.format("%.4f", currentLongitude)}\n\n已记录 ${photoLocations.size} 张照片"
        } else {
            "📍 正在获取位置...\n\n已记录 ${photoLocations.size} 张照片"
        }
        tvLocationInfo.text = locationText
        
        val relativeText = if (currentRelativeName.isNotEmpty()) {
            "👤 已选择: $currentRelativeRelation - $currentRelativeName"
        } else {
            "👤 点击选择要拜访的亲戚"
        }
        tvRelativeInfo.text = relativeText
    }

    companion object {
        fun getPhotoLocations(context: Context): List<PhotoLocation> {
            val prefs = context.getSharedPreferences("family_photos", Context.MODE_PRIVATE)
            val list = mutableListOf<PhotoLocation>()
            val json = prefs.getString("photo_locations", "[]")
            try {
                val jsonArray = JSONArray(json)
                for (i in 0 until jsonArray.length()) {
                    val jsonObject = jsonArray.getJSONObject(i)
                    val photoLocation = PhotoLocation(
                        id = jsonObject.getString("id"),
                        fileName = jsonObject.getString("fileName"),
                        latitude = jsonObject.getDouble("latitude"),
                        longitude = jsonObject.getDouble("longitude"),
                        address = jsonObject.getString("address"),
                        timestamp = jsonObject.getLong("timestamp"),
                        relativeRelation = jsonObject.optString("relativeRelation", ""),
                        relativeName = jsonObject.optString("relativeName", ""),
                        relativeId = jsonObject.optString("relativeId", ""),
                        photoUri = jsonObject.optString("photoUri", "")
                    )
                    list.add(photoLocation)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            return list
        }
        
        fun getPhotosByRelativeId(context: Context, relativeId: String): List<PhotoLocation> {
            return getPhotoLocations(context).filter { it.relativeId == relativeId }
        }
        
        fun savePhotoWithLocation(
            context: Context,
            latitude: Double,
            longitude: Double,
            relativeRelation: String,
            relativeName: String,
            relativeId: String = "",
            photoUri: String = ""
        ) {
            val prefs = context.getSharedPreferences("family_photos", Context.MODE_PRIVATE)
            val list = mutableListOf<PhotoLocation>()
            val json = prefs.getString("photo_locations", "[]")
            try {
                val jsonArray = JSONArray(json)
                for (i in 0 until jsonArray.length()) {
                    val jsonObject = jsonArray.getJSONObject(i)
                    val photoLocation = PhotoLocation(
                        id = jsonObject.getString("id"),
                        fileName = jsonObject.getString("fileName"),
                        latitude = jsonObject.getDouble("latitude"),
                        longitude = jsonObject.getDouble("longitude"),
                        address = jsonObject.getString("address"),
                        timestamp = jsonObject.getLong("timestamp"),
                        relativeRelation = jsonObject.optString("relativeRelation", ""),
                        relativeName = jsonObject.optString("relativeName", ""),
                        relativeId = jsonObject.optString("relativeId", ""),
                        photoUri = jsonObject.optString("photoUri", "")
                    )
                    list.add(photoLocation)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            
            val id = UUID.randomUUID().toString()
            val fileName = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
            val timestamp = System.currentTimeMillis()
            
            val photoLocation = PhotoLocation(
                id = id,
                fileName = "FAMILY_$fileName.jpg",
                latitude = latitude,
                longitude = longitude,
                address = "拜年地点",
                timestamp = timestamp,
                relativeRelation = relativeRelation,
                relativeName = relativeName,
                relativeId = relativeId,
                photoUri = photoUri
            )
            
            list.add(photoLocation)
            
            val jsonArray = JSONArray()
            for (pl in list) {
                val jsonObject = JSONObject()
                jsonObject.put("id", pl.id)
                jsonObject.put("fileName", pl.fileName)
                jsonObject.put("latitude", pl.latitude)
                jsonObject.put("longitude", pl.longitude)
                jsonObject.put("address", pl.address)
                jsonObject.put("timestamp", pl.timestamp)
                jsonObject.put("relativeRelation", pl.relativeRelation)
                jsonObject.put("relativeName", pl.relativeName)
                jsonObject.put("relativeId", pl.relativeId)
                jsonObject.put("photoUri", pl.photoUri)
                jsonArray.put(jsonObject)
            }
            prefs.edit().putString("photo_locations", jsonArray.toString()).apply()
        }
    }
}
