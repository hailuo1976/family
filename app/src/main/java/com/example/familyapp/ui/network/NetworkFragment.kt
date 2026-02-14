package com.example.familyapp.ui.network

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.familyapp.R
import com.example.familyapp.model.Relative
import com.example.familyapp.utils.RelativeManager
import com.google.android.material.switchmaterial.SwitchMaterial
import java.text.SimpleDateFormat
import java.util.*

class NetworkFragment : Fragment(), LocationListener {

    private lateinit var container: LinearLayout
    private lateinit var tvEmpty: TextView
    private lateinit var switchMonitor: SwitchMaterial
    private lateinit var tvNearbyInfo: TextView
    private lateinit var layoutRefreshRate: LinearLayout
    private lateinit var btnRefreshRate: TextView
    private lateinit var locationManager: LocationManager
    private var isMonitoring = false
    private var currentLat: Double = 0.0
    private var currentLon: Double = 0.0
    private var refreshInterval: Long = 5000
    private val refreshOptions = arrayOf("1秒", "5秒", "10秒", "30秒", "60秒")
    private val refreshValues = longArrayOf(1000, 5000, 10000, 30000, 60000)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val root = inflater.inflate(R.layout.fragment_network, container, false)
        
        locationManager = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        
        this.container = root.findViewById(R.id.relatives_container)
        this.tvEmpty = root.findViewById(R.id.tv_empty)
        this.switchMonitor = root.findViewById(R.id.switch_monitor)
        this.tvNearbyInfo = root.findViewById(R.id.tv_nearby_info)
        this.layoutRefreshRate = root.findViewById(R.id.layout_refresh_rate)
        this.btnRefreshRate = root.findViewById(R.id.btn_refresh_rate)
        
        val btnAddRelative = root.findViewById<TextView>(R.id.btn_add_relative)
        
        btnAddRelative.setOnClickListener {
            showAddRelativeDialog()
        }
        
        switchMonitor.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                startLocationMonitoring()
            } else {
                stopLocationMonitoring()
            }
        }
        
        btnRefreshRate.setOnClickListener {
            showRefreshRateDialog()
        }
        
        updateUI()
        
        return root
    }
    
    override fun onResume() {
        super.onResume()
        updateUI()
        if (switchMonitor.isChecked) {
            startLocationMonitoring()
        }
    }
    
    override fun onPause() {
        super.onPause()
        stopLocationMonitoring()
    }
    
    private fun startLocationMonitoring() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) 
            != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                100
            )
            switchMonitor.isChecked = false
            return
        }
        
        try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                refreshInterval,
                10f,
                this
            )
            locationManager.requestLocationUpdates(
                LocationManager.NETWORK_PROVIDER,
                refreshInterval,
                10f,
                this
            )
            isMonitoring = true
            tvNearbyInfo.text = "正在监控位置..."
            tvNearbyInfo.visibility = View.VISIBLE
            layoutRefreshRate.visibility = View.VISIBLE
        } catch (e: SecurityException) {
            e.printStackTrace()
            switchMonitor.isChecked = false
        }
    }
    
    private fun stopLocationMonitoring() {
        try {
            locationManager.removeUpdates(this)
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
        isMonitoring = false
        tvNearbyInfo.visibility = View.GONE
        layoutRefreshRate.visibility = View.GONE
    }
    
    private fun showRefreshRateDialog() {
        val currentIndex = refreshValues.indexOf(refreshInterval)
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择刷新频率")
            .setSingleChoiceItems(refreshOptions, currentIndex) { dialog, which ->
                refreshInterval = refreshValues[which]
                btnRefreshRate.text = refreshOptions[which]
                
                // 如果正在监控，重新启动以应用新频率
                if (isMonitoring) {
                    try {
                        locationManager.removeUpdates(this@NetworkFragment)
                        startLocationMonitoring()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                
                dialog.dismiss()
            }
            .setNegativeButton("取消", null)
            .show()
    }
    
    override fun onLocationChanged(location: Location) {
        currentLat = location.latitude
        currentLon = location.longitude
        // 更新共享的位置
        com.example.familyapp.utils.LocationManager.updateLocation(currentLat, currentLon)
        checkNearbyRelatives()
        updateUI()
    }
    
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    
    override fun onProviderEnabled(provider: String) {}
    
    override fun onProviderDisabled(provider: String) {}
    
    private fun checkNearbyRelatives() {
        val nearbyRelatives = RelativeManager.findNearbyRelatives(requireContext(), currentLat, currentLon, 100.0)
        
        if (nearbyRelatives.isNotEmpty()) {
            val names = nearbyRelatives.joinToString(", ") { "${it.relation} - ${it.name}" }
            tvNearbyInfo.text = "📍 附近关系: $names"
            tvNearbyInfo.visibility = View.VISIBLE
        } else {
            tvNearbyInfo.text = "附近暂无关系"
        }
    }
    
    private fun updateUI() {
        val relatives = RelativeManager.getRelatives(requireContext())
        container.removeAllViews()
        
        if (relatives.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            tvEmpty.text = "暂无关系记录\n\n点击下方按钮添加关系"
        } else {
            tvEmpty.visibility = View.GONE
            
            // 按距离排序：有位置的按距离由近到远，无位置的排在后面
            val sortedRelatives = if (currentLat != 0.0 && currentLon != 0.0) {
                relatives.sortedWith(compareBy { relative ->
                    if (relative.hasLocation()) {
                        RelativeManager.calculateDistance(currentLat, currentLon, relative.latitude, relative.longitude)
                    } else {
                        Double.MAX_VALUE
                    }
                })
            } else {
                relatives
            }
            
            for (relative in sortedRelatives) {
                val itemView = createRelativeItem(relative)
                container.addView(itemView)
            }
        }
    }
    
    private fun createRelativeItem(relative: Relative): View {
        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(24, 20, 24, 20)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener { showRelativeDetail(relative) }
        }
        
        val infoLayout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        }
        
        val relationView = TextView(requireContext()).apply {
            text = "${relative.relation} - ${relative.name}"
            textSize = 18f
            setTextColor(resources.getColor(R.color.purple_500, null))
        }
        
        val detailView = TextView(requireContext()).apply {
            val details = mutableListOf<String>()
            if (relative.address.isNotEmpty()) details.add("🏠 ${relative.address}")
            if (relative.phone.isNotEmpty()) details.add("📞 ${relative.phone}")
            
            // 计算并显示距离
            if (relative.hasLocation() && currentLat != 0.0 && currentLon != 0.0) {
                val distance = RelativeManager.calculateDistance(
                    currentLat, currentLon,
                    relative.latitude, relative.longitude
                )
                val distanceStr = if (distance < 1000) {
                    "${distance.toInt()}米"
                } else {
                    String.format("%.1f公里", distance / 1000)
                }
                details.add("📍 距离${distanceStr}")
            } else if (relative.hasLocation()) {
                details.add("📍 已设置位置")
            }
            
            details.add("📷 拜访${relative.visitCount}次")
            text = details.joinToString("  ")
            textSize = 13f
            setTextColor(resources.getColor(R.color.gray_600, null))
        }
        
        infoLayout.addView(relationView)
        infoLayout.addView(detailView)
        
        val editBtn = Button(requireContext()).apply {
            text = "编辑"
            setOnClickListener { showEditRelativeDialog(relative) }
        }
        
        layout.addView(infoLayout)
        layout.addView(editBtn)
        
        return layout
    }
    
    private fun showAddRelativeDialog() {
        val options = arrayOf("亲戚", "朋友")
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择类型")
            .setItems(options) { _, which ->
                if (which == 0) {
                    showRelativeCategoryDialog()
                } else {
                    showFriendTypeDialog()
                }
            }
            .show()
    }
    
    private fun showRelativeCategoryDialog() {
        val options = arrayOf("长辈", "同辈", "晚辈")
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择辈分")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showElderRelationDialog()
                    1 -> showPeerRelationDialog()
                    2 -> showJuniorRelationDialog()
                }
            }
            .show()
    }
    
    private fun showElderRelationDialog() {
        val options = arrayOf("父亲", "母亲", "爷爷", "奶奶", "外公", "外婆", "叔叔", "阿姨", "舅舅", "姑姑", "伯父", "伯母", "其他长辈")
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择长辈关系")
            .setItems(options) { _, which ->
                showRelativeFormDialog(null, options[which])
            }
            .show()
    }
    
    private fun showPeerRelationDialog() {
        val options = arrayOf("哥哥", "姐姐", "弟弟", "妹妹", "堂兄弟", "堂姐妹", "表兄弟", "表姐妹", "其他同辈")
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择同辈关系")
            .setItems(options) { _, which ->
                showRelativeFormDialog(null, options[which])
            }
            .show()
    }
    
    private fun showJuniorRelationDialog() {
        val options = arrayOf("儿子", "女儿", "侄子", "侄女", "外甥", "外甥女", "孙子", "孙女", "其他晚辈")
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择晚辈关系")
            .setItems(options) { _, which ->
                showRelativeFormDialog(null, options[which])
            }
            .show()
    }
    
    private fun showFriendTypeDialog() {
        val options = arrayOf("同学", "同事", "老乡", "朋友", "其他")
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择朋友类型")
            .setItems(options) { _, which ->
                showRelativeFormDialog(null, options[which])
            }
            .show()
    }
    
    private val photoPickerLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            val location = getLocationFromPhoto(uri)
            if (location != null) {
                pendingTempLat = location.first
                pendingTempLon = location.second
                pendingPhotoUri = uri
                pendingTvLocationInfo?.text = "已从照片获取位置: ${String.format("%.4f", location.first)}, ${String.format("%.4f", location.second)}"
                Toast.makeText(requireContext(), "已从照片获取位置信息", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "该照片没有位置信息", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    private var pendingTempLat: Double = 0.0
    private var pendingTempLon: Double = 0.0
    private var pendingTvLocationInfo: TextView? = null
    private var pendingPhotoUri: Uri? = null
    
    private fun getLocationFromPhoto(uri: Uri): Pair<Double, Double>? {
        return try {
            // 方法1: 复制到临时文件读取（最可靠）
            val tempFile = java.io.File(requireContext().cacheDir, "temp_photo_${System.currentTimeMillis()}.jpg")
            val inputStream = requireContext().contentResolver.openInputStream(uri)
            if (inputStream != null) {
                val outputStream = java.io.FileOutputStream(tempFile)
                val buffer = ByteArray(8192)
                var bytesRead: Int
                while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    outputStream.write(buffer, 0, bytesRead)
                }
                inputStream.close()
                outputStream.flush()
                outputStream.close()
                
                // 确保文件写入完成
                Thread.sleep(100)
                
                if (tempFile.exists() && tempFile.length() > 0) {
                    val exif = android.media.ExifInterface(tempFile.absolutePath)
                    
                    // 方法1a: 使用getLatLong
                    val latLong = FloatArray(2)
                    if (exif.getLatLong(latLong)) {
                        tempFile.delete()
                        return Pair(latLong[0].toDouble(), latLong[1].toDouble())
                    }
                    
                    // 方法1b: 手动解析GPS属性
                    val latRef = exif.getAttribute(android.media.ExifInterface.TAG_GPS_LATITUDE_REF)
                    val lat = exif.getAttribute(android.media.ExifInterface.TAG_GPS_LATITUDE)
                    val lonRef = exif.getAttribute(android.media.ExifInterface.TAG_GPS_LONGITUDE_REF)
                    val lon = exif.getAttribute(android.media.ExifInterface.TAG_GPS_LONGITUDE)
                    
                    tempFile.delete()
                    
                    if (!lat.isNullOrEmpty() && !lon.isNullOrEmpty()) {
                        val latitude = convertGpsToDecimal(lat, latRef ?: "N")
                        val longitude = convertGpsToDecimal(lon, lonRef ?: "E")
                        if (latitude != 0.0 && longitude != 0.0) {
                            return Pair(latitude, longitude)
                        }
                    }
                }
            }
            
            // 方法2: 尝试从文件路径读取
            val filePath = getFilePathFromUri(uri)
            if (filePath != null) {
                val file = java.io.File(filePath)
                if (file.exists()) {
                    val exif = android.media.ExifInterface(filePath)
                    val latLong = FloatArray(2)
                    if (exif.getLatLong(latLong)) {
                        return Pair(latLong[0].toDouble(), latLong[1].toDouble())
                    }
                    
                    val latRef = exif.getAttribute(android.media.ExifInterface.TAG_GPS_LATITUDE_REF)
                    val lat = exif.getAttribute(android.media.ExifInterface.TAG_GPS_LATITUDE)
                    val lonRef = exif.getAttribute(android.media.ExifInterface.TAG_GPS_LONGITUDE_REF)
                    val lon = exif.getAttribute(android.media.ExifInterface.TAG_GPS_LONGITUDE)
                    
                    if (!lat.isNullOrEmpty() && !lon.isNullOrEmpty()) {
                        val latitude = convertGpsToDecimal(lat, latRef ?: "N")
                        val longitude = convertGpsToDecimal(lon, lonRef ?: "E")
                        if (latitude != 0.0 && longitude != 0.0) {
                            return Pair(latitude, longitude)
                        }
                    }
                }
            }
            
            null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    private fun getFilePathFromUri(uri: Uri): String? {
        return try {
            val projection = arrayOf(MediaStore.Images.Media.DATA)
            val cursor = requireContext().contentResolver.query(uri, projection, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val columnIndex = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
                    return it.getString(columnIndex)
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }
    
    private fun convertGpsToDecimal(gps: String, ref: String): Double {
        try {
            val parts = gps.split(",")
            if (parts.size >= 3) {
                val degrees = parts[0].split("/").let { 
                    if (it.size == 2) it[0].toDouble() / it[1].toDouble() else it[0].toDouble() 
                }
                val minutes = parts[1].split("/").let { 
                    if (it.size == 2) it[0].toDouble() / it[1].toDouble() else it[1].toDouble() 
                }
                val seconds = parts[2].split("/").let { 
                    if (it.size == 2) it[0].toDouble() / it[1].toDouble() else it[2].toDouble() 
                }
                
                var decimal = degrees + minutes / 60.0 + seconds / 3600.0
                if (ref == "S" || ref == "W") {
                    decimal = -decimal
                }
                return decimal
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return 0.0
    }
    
    private fun showRelativeFormDialog(existingRelative: Relative?, relation: String = "") {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_relative_form, null)
        
        val etName = dialogView.findViewById<EditText>(R.id.et_name)
        val etPhone = dialogView.findViewById<EditText>(R.id.et_phone)
        val etAddress = dialogView.findViewById<EditText>(R.id.et_address)
        val etNotes = dialogView.findViewById<EditText>(R.id.et_notes)
        val tvRelation = dialogView.findViewById<TextView>(R.id.tv_relation)
        val btnSetLocation = dialogView.findViewById<Button>(R.id.btn_set_location)
        val btnSelectPhoto = dialogView.findViewById<Button>(R.id.btn_select_photo)
        val tvLocationInfo = dialogView.findViewById<TextView>(R.id.tv_location_info)
        
        var selectedRelation = existingRelative?.relation ?: relation
        tvRelation.text = "关系: $selectedRelation"
        
        if (selectedRelation.isEmpty()) {
            val options = arrayOf("父亲", "母亲", "爷爷", "奶奶", "外公", "外婆", "叔叔", "阿姨", "舅舅", "姑姑", "堂兄弟", "表姐妹", "其他")
            AlertDialog.Builder(requireContext())
                .setTitle("选择关系")
                .setItems(options) { _, which ->
                    selectedRelation = options[which]
                    tvRelation.text = "关系: $selectedRelation"
                }
                .show()
        }
        
        existingRelative?.let {
            etName.setText(it.name)
            etPhone.setText(it.phone)
            etAddress.setText(it.address)
            etNotes.setText(it.notes)
            if (it.hasLocation()) {
                tvLocationInfo.text = "已设置位置: ${String.format("%.4f", it.latitude)}, ${String.format("%.4f", it.longitude)}"
            }
        }
        
        var tempLat = existingRelative?.latitude ?: 0.0
        var tempLon = existingRelative?.longitude ?: 0.0
        pendingTvLocationInfo = tvLocationInfo
        
        btnSetLocation.setOnClickListener {
            if (currentLat != 0.0 && currentLon != 0.0) {
                tempLat = currentLat
                tempLon = currentLon
                tvLocationInfo.text = "已设置当前位置: ${String.format("%.4f", tempLat)}, ${String.format("%.4f", tempLon)}"
            } else {
                Toast.makeText(requireContext(), "请先开启位置监控获取当前位置", Toast.LENGTH_SHORT).show()
            }
        }
        
        btnSelectPhoto.setOnClickListener {
            pendingTempLat = tempLat
            pendingTempLon = tempLon
            try {
                photoPickerLauncher.launch("image/*")
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "无法打开图库", Toast.LENGTH_SHORT).show()
            }
        }
        
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(if (existingRelative != null) "编辑关系" else "添加关系")
            .setView(dialogView)
            .setPositiveButton("保存", null)
            .setNegativeButton("取消", null)
            .create()
        
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = etName.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(requireContext(), "请输入姓名", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                
                // 使用从照片获取的位置或当前位置
                val finalLat = if (pendingTempLat != 0.0) pendingTempLat else tempLat
                val finalLon = if (pendingTempLon != 0.0) pendingTempLon else tempLon
                
                val relative = Relative(
                    id = existingRelative?.id ?: UUID.randomUUID().toString(),
                    relation = selectedRelation,
                    name = name,
                    phone = etPhone.text.toString().trim(),
                    address = etAddress.text.toString().trim(),
                    latitude = finalLat,
                    longitude = finalLon,
                    notes = etNotes.text.toString().trim(),
                    visitCount = existingRelative?.visitCount ?: 0,
                    lastVisitTime = existingRelative?.lastVisitTime ?: 0,
                    createTime = existingRelative?.createTime ?: System.currentTimeMillis()
                )
                
                if (existingRelative != null) {
                    RelativeManager.updateRelative(requireContext(), relative)
                } else {
                    RelativeManager.addRelative(requireContext(), relative)
                }
                
                // 如果从照片获取了位置，保存关联照片
                if (pendingPhotoUri != null && finalLat != 0.0 && finalLon != 0.0) {
                    savePhotoForRelative(relative.id, selectedRelation, name, finalLat, finalLon, pendingPhotoUri!!)
                }
                
                // 重置pending值
                pendingTempLat = 0.0
                pendingTempLon = 0.0
                pendingTvLocationInfo = null
                pendingPhotoUri = null
                
                updateUI()
                dialog.dismiss()
                Toast.makeText(requireContext(), "已保存", Toast.LENGTH_SHORT).show()
            }
        }
        
        dialog.show()
    }
    
    private fun savePhotoForRelative(relativeId: String, relation: String, name: String, lat: Double, lon: Double, photoUri: Uri) {
        try {
            val id = UUID.randomUUID().toString()
            val timestamp = System.currentTimeMillis()
            val fileName = "IMPORTED_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())}.jpg"
            
            // 将照片复制到APP私有目录，确保重启后仍可访问
            val savedPhotoUri = copyPhotoToPrivateStorage(photoUri, fileName)
            
            val photoLocation = com.example.familyapp.ui.camera.PhotoLocation(
                id = id,
                fileName = fileName,
                latitude = lat,
                longitude = lon,
                address = "从照片导入",
                timestamp = timestamp,
                relativeRelation = relation,
                relativeName = name,
                relativeId = relativeId,
                photoUri = savedPhotoUri
            )
            
            // 保存到照片列表
            val prefs = requireContext().getSharedPreferences("family_photos", android.content.Context.MODE_PRIVATE)
            val list = mutableListOf<com.example.familyapp.ui.camera.PhotoLocation>()
            val json = prefs.getString("photo_locations", "[]")
            try {
                val jsonArray = org.json.JSONArray(json)
                for (i in 0 until jsonArray.length()) {
                    val jsonObject = jsonArray.getJSONObject(i)
                    val pl = com.example.familyapp.ui.camera.PhotoLocation(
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
                    list.add(pl)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            
            list.add(photoLocation)
            
            val jsonArray = org.json.JSONArray()
            for (pl in list) {
                val jsonObject = org.json.JSONObject()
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
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    private fun copyPhotoToPrivateStorage(sourceUri: Uri, fileName: String): String {
        try {
            // 创建APP私有照片目录
            val photosDir = java.io.File(requireContext().filesDir, "imported_photos")
            if (!photosDir.exists()) {
                photosDir.mkdirs()
            }
            
            val destFile = java.io.File(photosDir, fileName)
            
            // 复制文件
            val inputStream = requireContext().contentResolver.openInputStream(sourceUri)
            if (inputStream != null) {
                val outputStream = java.io.FileOutputStream(destFile)
                val buffer = ByteArray(8192)
                var bytesRead: Int
                while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    outputStream.write(buffer, 0, bytesRead)
                }
                inputStream.close()
                outputStream.flush()
                outputStream.close()
                
                // 返回FileProvider URI
                val fileProviderUri = androidx.core.content.FileProvider.getUriForFile(
                    requireContext(),
                    "${requireContext().packageName}.fileprovider",
                    destFile
                )
                return fileProviderUri.toString()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return ""
    }
    
    private fun showEditRelativeDialog(relative: Relative) {
        val options = arrayOf("查看详情", "编辑信息", "删除")
        AlertDialog.Builder(requireContext())
            .setTitle("${relative.relation} - ${relative.name}")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showRelativeDetail(relative)
                    1 -> showRelativeFormDialog(relative)
                    2 -> showDeleteConfirmDialog(relative)
                }
            }
            .show()
    }
    
    private fun showRelativeDetail(relative: Relative) {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
        val photos = com.example.familyapp.ui.camera.CameraFragment.getPhotosByRelativeId(requireContext(), relative.id)
        
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_relative_detail, null)
        
        val tvRelation = dialogView.findViewById<TextView>(R.id.tv_relation)
        val tvName = dialogView.findViewById<TextView>(R.id.tv_name)
        val tvPhone = dialogView.findViewById<TextView>(R.id.tv_phone)
        val tvAddress = dialogView.findViewById<TextView>(R.id.tv_address)
        val tvLocation = dialogView.findViewById<TextView>(R.id.tv_location)
        val tvNotes = dialogView.findViewById<TextView>(R.id.tv_notes)
        val tvVisitCount = dialogView.findViewById<TextView>(R.id.tv_visit_count)
        val tvPhotoCount = dialogView.findViewById<TextView>(R.id.tv_photo_count)
        val tvLastVisit = dialogView.findViewById<TextView>(R.id.tv_last_visit)
        val tvNoPhotos = dialogView.findViewById<TextView>(R.id.tv_no_photos)
        val rvPhotos = dialogView.findViewById<RecyclerView>(R.id.rv_photos)
        val btnMap = dialogView.findViewById<Button>(R.id.btn_map)
        val btnEdit = dialogView.findViewById<Button>(R.id.btn_edit)
        
        tvRelation.text = "关系: ${relative.relation}"
        tvName.text = "姓名: ${relative.name}"
        
        if (relative.phone.isNotEmpty()) {
            tvPhone.text = "电话: ${relative.phone}"
            tvPhone.visibility = View.VISIBLE
        }
        
        if (relative.address.isNotEmpty()) {
            tvAddress.text = "地址: ${relative.address}"
            tvAddress.visibility = View.VISIBLE
        }
        
        if (relative.hasLocation()) {
            tvLocation.text = "位置: ${String.format("%.4f", relative.latitude)}, ${String.format("%.4f", relative.longitude)}"
            tvLocation.visibility = View.VISIBLE
        }
        
        if (relative.notes.isNotEmpty()) {
            tvNotes.text = "备注: ${relative.notes}"
            tvNotes.visibility = View.VISIBLE
        }
        
        tvVisitCount.text = "拜访次数: ${relative.visitCount}次"
        tvPhotoCount.text = "关联照片: ${photos.size}张"
        
        if (relative.lastVisitTime > 0) {
            tvLastVisit.text = "最近拜访: ${dateFormat.format(Date(relative.lastVisitTime))}"
            tvLastVisit.visibility = View.VISIBLE
        }
        
        // 设置照片列表
        if (photos.isEmpty()) {
            tvNoPhotos.visibility = View.VISIBLE
            rvPhotos.visibility = View.GONE
        } else {
            tvNoPhotos.visibility = View.GONE
            rvPhotos.visibility = View.VISIBLE
            rvPhotos.layoutManager = GridLayoutManager(requireContext(), 2)
            rvPhotos.adapter = PhotoThumbnailAdapter(photos, dateFormat)
        }
        
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()
        
        btnMap.setOnClickListener {
            openLocationOnMap(relative)
            dialog.dismiss()
        }
        
        btnEdit.setOnClickListener {
            showRelativeFormDialog(relative)
            dialog.dismiss()
        }
        
        dialog.show()
    }
    
    private fun openPhotoLocationOnMap(photo: com.example.familyapp.ui.camera.PhotoLocation) {
        if (photo.latitude == 0.0 && photo.longitude == 0.0) {
            Toast.makeText(requireContext(), "该位置信息未记录", Toast.LENGTH_SHORT).show()
            return
        }
        
        try {
            val (bdLat, bdLon) = wgs84ToBd09(photo.latitude, photo.longitude)
            val uri = Uri.parse("baidumap://map/marker?location=$bdLat,$bdLon&title=${photo.fileName}&content=${photo.relativeName}&src=拜年访友&coord_type=bd09ll")
            val intent = Intent(Intent.ACTION_VIEW, uri)
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "请安装百度地图应用", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun openLocationOnMap(relative: Relative) {
        if (!relative.hasLocation()) {
            Toast.makeText(requireContext(), "该关系未设置位置", Toast.LENGTH_SHORT).show()
            return
        }
        
        try {
            val (bdLat, bdLon) = wgs84ToBd09(relative.latitude, relative.longitude)
            val uri = Uri.parse("baidumap://map/marker?location=$bdLat,$bdLon&title=${relative.name}&content=${relative.address}&src=拜年访友&coord_type=bd09ll")
            val intent = Intent(Intent.ACTION_VIEW, uri)
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "请安装百度地图应用", Toast.LENGTH_SHORT).show()
        }
    }
    
    private val xPi = Math.PI * 3000.0 / 180.0
    
    private fun wgs84ToGcj02(wgsLat: Double, wgsLon: Double): Pair<Double, Double> {
        val a = 6378245.0
        val ee = 0.00669342162296594323
        
        var dLat = transformLat(wgsLon - 105.0, wgsLat - 35.0)
        var dLon = transformLon(wgsLon - 105.0, wgsLat - 35.0)
        val radLat = wgsLat / 180.0 * Math.PI
        var magic = Math.sin(radLat)
        magic = 1 - ee * magic * magic
        val sqrtMagic = Math.sqrt(magic)
        dLat = (dLat * 180.0) / ((a * (1 - ee)) / (magic * sqrtMagic) * Math.PI)
        dLon = (dLon * 180.0) / (a / sqrtMagic * Math.cos(radLat) * Math.PI)
        
        return Pair(wgsLat + dLat, wgsLon + dLon)
    }
    
    private fun gcj02ToBd09(gcjLat: Double, gcjLon: Double): Pair<Double, Double> {
        val z = Math.sqrt(gcjLon * gcjLon + gcjLat * gcjLat) + 0.00002 * Math.sin(gcjLat * xPi)
        val theta = Math.atan2(gcjLat, gcjLon) + 0.000003 * Math.cos(gcjLon * xPi)
        val bdLon = z * Math.cos(theta) + 0.0065
        val bdLat = z * Math.sin(theta) + 0.006
        return Pair(bdLat, bdLon)
    }
    
    private fun wgs84ToBd09(wgsLat: Double, wgsLon: Double): Pair<Double, Double> {
        val (gcjLat, gcjLon) = wgs84ToGcj02(wgsLat, wgsLon)
        return gcj02ToBd09(gcjLat, gcjLon)
    }
    
    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * Math.sqrt(Math.abs(x))
        ret += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        ret += (20.0 * Math.sin(y * Math.PI) + 40.0 * Math.sin(y / 3.0 * Math.PI)) * 2.0 / 3.0
        ret += (160.0 * Math.sin(y / 12.0 * Math.PI) + 320 * Math.sin(y * Math.PI / 30.0)) * 2.0 / 3.0
        return ret
    }
    
    private fun transformLon(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * Math.sqrt(Math.abs(x))
        ret += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        ret += (20.0 * Math.sin(x * Math.PI) + 40.0 * Math.sin(x / 3.0 * Math.PI)) * 2.0 / 3.0
        ret += (150.0 * Math.sin(x / 12.0 * Math.PI) + 300.0 * Math.sin(x / 30.0 * Math.PI)) * 2.0 / 3.0
        return ret
    }
    
    private fun showDeleteConfirmDialog(relative: Relative) {
        AlertDialog.Builder(requireContext())
            .setTitle("删除关系")
            .setMessage("确定要删除 ${relative.relation} - ${relative.name} 吗？")
            .setPositiveButton("删除") { _, _ ->
                RelativeManager.deleteRelative(requireContext(), relative.id)
                updateUI()
                Toast.makeText(requireContext(), "已删除", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }
    
    inner class PhotoThumbnailAdapter(
        private val photos: List<com.example.familyapp.ui.camera.PhotoLocation>,
        private val dateFormat: SimpleDateFormat
    ) : RecyclerView.Adapter<PhotoThumbnailAdapter.ViewHolder>() {
        
        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val ivThumbnail: ImageView = view.findViewById(R.id.iv_thumbnail)
            val tvFileName: TextView = view.findViewById(R.id.tv_file_name)
            val tvTime: TextView = view.findViewById(R.id.tv_time)
        }
        
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_photo_thumbnail, parent, false)
            return ViewHolder(view)
        }
        
        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val photo = photos[position]
            holder.tvFileName.text = photo.fileName
            holder.tvTime.text = dateFormat.format(Date(photo.timestamp))
            
            // 异步加载缩略图
            Thread {
                try {
                    val bitmap = loadThumbnailSync(photo.fileName, photo.photoUri)
                    activity?.runOnUiThread {
                        if (bitmap != null) {
                            holder.ivThumbnail.setImageBitmap(bitmap)
                        } else {
                            holder.ivThumbnail.setImageResource(R.drawable.ic_camera)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    activity?.runOnUiThread {
                        holder.ivThumbnail.setImageResource(R.drawable.ic_camera)
                    }
                }
            }.start()
            
            // 点击显示选择对话框
            holder.itemView.setOnClickListener {
                showPhotoOptionsDialog(photo)
            }
        }
        
        override fun getItemCount() = photos.size
        
        private fun showPhotoOptionsDialog(photo: com.example.familyapp.ui.camera.PhotoLocation) {
            val options = mutableListOf<String>()
            options.add("查看图片")
            if (photo.latitude != 0.0 && photo.longitude != 0.0) {
                options.add("在地图上查看位置")
            }
            
            AlertDialog.Builder(requireContext())
                .setTitle(photo.fileName)
                .setItems(options.toTypedArray()) { _, which ->
                    when (which) {
                        0 -> openImage(photo)
                        1 -> openPhotoLocationOnMap(photo)
                    }
                }
                .show()
        }
        
        private fun openImage(photo: com.example.familyapp.ui.camera.PhotoLocation) {
            try {
                // 方法0: 直接使用保存的photoUri
                if (photo.photoUri.isNotEmpty()) {
                    try {
                        val uri = Uri.parse(photo.photoUri)
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "image/*")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(intent)
                        return
                    } catch (e: Exception) {
                        // URI可能已失效，继续尝试其他方法
                    }
                }
                
                // 方法1: 从MediaStore查找
                val projection = arrayOf(
                    MediaStore.Images.Media._ID, 
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.DATA
                )
                val cursor = requireContext().contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    "${MediaStore.Images.Media.DISPLAY_NAME} = ?",
                    arrayOf(photo.fileName),
                    null
                )
                
                cursor?.use {
                    if (it.moveToFirst()) {
                        val idColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                        val dataColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
                        val id = it.getLong(idColumn)
                        val filePath = it.getString(dataColumn)
                        
                        // 先尝试用文件路径打开
                        if (filePath != null) {
                            val file = java.io.File(filePath)
                            if (file.exists()) {
                                try {
                                    val uri = androidx.core.content.FileProvider.getUriForFile(
                                        requireContext(),
                                        "${requireContext().packageName}.fileprovider",
                                        file
                                    )
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "image/*")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    startActivity(intent)
                                    return
                                } catch (e: Exception) {
                                    // FileProvider失败，尝试其他方式
                                }
                            }
                        }
                        
                        // 用Content URI打开
                        val contentUri = Uri.withAppendedPath(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            id.toString()
                        )
                        
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(contentUri, "image/*")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(intent)
                        return
                    }
                }
                
                // 方法2: 从Pictures/FamilyApp目录查找
                val dir = java.io.File(
                    android.os.Environment.getExternalStoragePublicDirectory(
                        android.os.Environment.DIRECTORY_PICTURES
                    ), "FamilyApp"
                )
                val file = java.io.File(dir, photo.fileName)
                if (file.exists()) {
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        requireContext(),
                        "${requireContext().packageName}.fileprovider",
                        file
                    )
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "image/*")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(intent)
                    return
                }
                
                Toast.makeText(requireContext(), "找不到图片文件，可能已被删除或移动", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(requireContext(), "无法打开图片: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
        
        private fun loadThumbnailSync(fileName: String, photoUriStr: String): android.graphics.Bitmap? {
            // 方法0: 直接从photoUri加载
            if (photoUriStr.isNotEmpty()) {
                try {
                    val uri = Uri.parse(photoUriStr)
                    val inputStream = requireContext().contentResolver.openInputStream(uri)
                    if (inputStream != null) {
                        val bitmap = android.graphics.BitmapFactory.decodeStream(inputStream)
                        inputStream.close()
                        if (bitmap != null) {
                            val maxDim = Math.max(bitmap.width, bitmap.height)
                            if (maxDim > 200) {
                                val scale = 200f / maxDim
                                val newWidth = (bitmap.width * scale).toInt()
                                val newHeight = (bitmap.height * scale).toInt()
                                return android.graphics.Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
                            }
                            return bitmap
                        }
                    }
                } catch (e: Exception) {
                    // URI可能已失效，继续尝试其他方法
                }
            }
            
            // 方法1: 从MediaStore查询
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATA
            )
            
            val cursor = requireContext().contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Images.Media.DISPLAY_NAME} = ?",
                arrayOf(fileName),
                null
            )
            
            cursor?.use {
                if (it.moveToFirst()) {
                    val idColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val dataColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
                    val id = it.getLong(idColumn)
                    val filePath = it.getString(dataColumn)
                    
                    // 尝试从文件路径加载
                    if (filePath != null) {
                        val file = java.io.File(filePath)
                        if (file.exists()) {
                            val options = android.graphics.BitmapFactory.Options()
                            options.inJustDecodeBounds = true
                            android.graphics.BitmapFactory.decodeFile(filePath, options)
                            
                            val scale = Math.max(1, Math.min(options.outWidth, options.outHeight) / 200)
                            
                            val options2 = android.graphics.BitmapFactory.Options()
                            options2.inSampleSize = scale
                            val bitmap = android.graphics.BitmapFactory.decodeFile(filePath, options2)
                            if (bitmap != null) return bitmap
                        }
                    }
                    
                    // 从URI加载
                    val contentUri = Uri.withAppendedPath(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id.toString()
                    )
                    
                    try {
                        val inputStream = requireContext().contentResolver.openInputStream(contentUri)
                        if (inputStream != null) {
                            val bitmap = android.graphics.BitmapFactory.decodeStream(inputStream)
                            inputStream.close()
                            if (bitmap != null) {
                                // 缩放
                                val maxDim = Math.max(bitmap.width, bitmap.height)
                                if (maxDim > 200) {
                                    val scale = 200f / maxDim
                                    val newWidth = (bitmap.width * scale).toInt()
                                    val newHeight = (bitmap.height * scale).toInt()
                                    return android.graphics.Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
                                }
                                return bitmap
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
            
            // 方法2: 从Pictures/FamilyApp目录查找
            try {
                val dir = java.io.File(
                    android.os.Environment.getExternalStoragePublicDirectory(
                        android.os.Environment.DIRECTORY_PICTURES
                    ), "FamilyApp"
                )
                
                if (dir.exists() && dir.isDirectory) {
                    val files = dir.listFiles()
                    files?.forEach { file ->
                        if (file.name == fileName && file.exists()) {
                            val options = android.graphics.BitmapFactory.Options()
                            options.inJustDecodeBounds = true
                            android.graphics.BitmapFactory.decodeFile(file.absolutePath, options)
                            
                            val scale = Math.max(1, Math.min(options.outWidth, options.outHeight) / 200)
                            
                            val options2 = android.graphics.BitmapFactory.Options()
                            options2.inSampleSize = scale
                            return android.graphics.BitmapFactory.decodeFile(file.absolutePath, options2)
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            
            return null
        }
    }
}
