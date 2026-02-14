package com.example.familyapp.ui.home

import android.Manifest
import android.app.AlertDialog
import android.content.ContentValues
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
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.familyapp.R
import com.example.familyapp.ui.camera.PhotoLocation
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

class HomeFragment : Fragment() {

    private lateinit var tvPhotoCount: TextView
    private lateinit var tvLocationCount: TextView
    private lateinit var tvNetworkCount: TextView
    private lateinit var locationManager: LocationManager
    
    private var currentLatitude: Double = 0.0
    private var currentLongitude: Double = 0.0
    private var currentRelativeRelation: String = ""
    private var currentRelativeName: String = ""
    private var currentRelativeId: String = ""
    private var photoUri: Uri? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locationGranted) {
            getCurrentLocation()
        }
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            checkLocationAndOpenCamera()
        } else {
            Toast.makeText(requireContext(), "需要相机权限才能拍照", Toast.LENGTH_SHORT).show()
        }
    }

    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            savePhotoLocation()
            Toast.makeText(requireContext(), "照片已保存！", Toast.LENGTH_SHORT).show()
            updateCounts()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val root = inflater.inflate(R.layout.fragment_home, container, false)
        
        locationManager = requireContext().getSystemService(android.content.Context.LOCATION_SERVICE) as LocationManager
        
        initViews(root)
        setupClickListeners(root)
        updateCounts()
        
        return root
    }
    
    override fun onResume() {
        super.onResume()
        updateCounts()
        checkLocationPermission()
    }
    
    private fun initViews(root: View) {
        tvPhotoCount = root.findViewById(R.id.tv_photo_count)
        tvLocationCount = root.findViewById(R.id.tv_location_count)
        tvNetworkCount = root.findViewById(R.id.tv_network_count)
    }
    
    private fun setupClickListeners(root: View) {
        val btnTakePhoto = root.findViewById<LinearLayout>(R.id.btn_take_photo)
        val btnViewPhotos = root.findViewById<LinearLayout>(R.id.btn_view_photos)
        val btnViewLocations = root.findViewById<LinearLayout>(R.id.btn_view_locations)
        val btnViewNetwork = root.findViewById<LinearLayout>(R.id.btn_view_network)
        
        btnTakePhoto.setOnClickListener {
            showPhotoOptions()
        }
        
        btnViewPhotos.setOnClickListener {
            openGallery()
        }
        
        btnViewLocations.setOnClickListener {
            showLocationList()
        }
        
        btnViewNetwork.setOnClickListener {
            navigateToNetwork()
        }
    }
    
    private fun navigateToNetwork() {
        try {
            val bottomNav = requireActivity().findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottom_navigation)
            bottomNav.selectedItemId = R.id.nav_network
        } catch (e: Exception) {
            e.printStackTrace()
        }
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
        }
    }
    
    private fun getCurrentLocation() {
        val (lat, lon) = com.example.familyapp.utils.LocationManager.getCurrentLocation(requireContext())
        currentLatitude = lat
        currentLongitude = lon
    }
    
    private fun showPhotoOptions() {
        val relatives = com.example.familyapp.utils.RelativeManager.getRelatives(requireContext())
        
        if (relatives.isEmpty()) {
            AlertDialog.Builder(requireContext())
                .setTitle("📷 拍照记录")
                .setMessage("是否开始拍照？\n\n提示：可以先新建关系再拍照，这样可以关联照片和关系。")
                .setPositiveButton("新建关系") { _, _ ->
                    showNewRelativeDialog()
                }
                .setNegativeButton("直接拍照") { _, _ ->
                    currentRelativeRelation = ""
                    currentRelativeName = ""
                    currentRelativeId = ""
                    checkCameraPermission()
                }
                .setNeutralButton("取消", null)
                .show()
        } else {
            val options = relatives.map { "${it.relation} - ${it.name}" }.toTypedArray()
                .plus("➕ 新建关系")
                .plus("不选择，直接拍照")
            
            AlertDialog.Builder(requireContext())
                .setTitle("👤 选择要拜访的关系")
                .setItems(options) { _, which ->
                    when {
                        which < relatives.size -> {
                            currentRelativeRelation = relatives[which].relation
                            currentRelativeName = relatives[which].name
                            currentRelativeId = relatives[which].id
                            checkCameraPermission()
                        }
                        which == relatives.size -> {
                            showNewRelativeDialog()
                        }
                        else -> {
                            currentRelativeRelation = ""
                            currentRelativeName = ""
                            currentRelativeId = ""
                            checkCameraPermission()
                        }
                    }
                }
                .show()
        }
    }
    
    private fun showNewRelativeDialog() {
        // 先选择类型
        val typeOptions = arrayOf("亲戚", "朋友")
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择类型")
            .setItems(typeOptions) { _, typeWhich ->
                if (typeWhich == 0) {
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
                showQuickNewRelativeDialog(options[which])
            }
            .show()
    }
    
    private fun showPeerRelationDialog() {
        val options = arrayOf("哥哥", "姐姐", "弟弟", "妹妹", "堂兄弟", "堂姐妹", "表兄弟", "表姐妹", "其他同辈")
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择同辈关系")
            .setItems(options) { _, which ->
                showQuickNewRelativeDialog(options[which])
            }
            .show()
    }
    
    private fun showJuniorRelationDialog() {
        val options = arrayOf("儿子", "女儿", "侄子", "侄女", "外甥", "外甥女", "孙子", "孙女", "其他晚辈")
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择晚辈关系")
            .setItems(options) { _, which ->
                showQuickNewRelativeDialog(options[which])
            }
            .show()
    }
    
    private fun showFriendTypeDialog() {
        val options = arrayOf("同学", "同事", "老乡", "朋友", "其他")
        
        AlertDialog.Builder(requireContext())
            .setTitle("选择朋友类型")
            .setItems(options) { _, which ->
                showQuickNewRelativeDialog(options[which])
            }
            .show()
    }
    
    private fun showQuickNewRelativeDialog(relation: String) {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_quick_new_relative, null)
        val etName = dialogView.findViewById<android.widget.EditText>(R.id.et_name)
        val tvRelation = dialogView.findViewById<android.widget.TextView>(R.id.tv_relation)
        
        tvRelation.text = "关系: $relation"
        
        AlertDialog.Builder(requireContext())
            .setTitle("新建关系")
            .setView(dialogView)
            .setPositiveButton("新建并拍照") { _, _ ->
                val name = etName.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(requireContext(), "请输入姓名", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                
                // 创建新关系
                val newRelative = com.example.familyapp.model.Relative(
                    id = java.util.UUID.randomUUID().toString(),
                    relation = relation,
                    name = name,
                    phone = "",
                    address = "",
                    latitude = 0.0,
                    longitude = 0.0,
                    notes = "",
                    visitCount = 0,
                    lastVisitTime = 0,
                    createTime = System.currentTimeMillis()
                )
                
                com.example.familyapp.utils.RelativeManager.addRelative(requireContext(), newRelative)
                
                // 设置当前关系并继续拍照
                currentRelativeRelation = relation
                currentRelativeName = name
                currentRelativeId = newRelative.id
                
                Toast.makeText(requireContext(), "已新建关系: $relation - $name", Toast.LENGTH_SHORT).show()
                checkCameraPermission()
            }
            .setNegativeButton("取消", null)
            .show()
    }
    
    private fun loadRelatives(): List<Pair<String, String>> {
        return com.example.familyapp.utils.RelativeManager.getRelatives(requireContext()).map { 
            Pair(it.relation, it.name) 
        }
    }
    
    private fun checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            checkLocationAndOpenCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    
    private fun checkLocationAndOpenCamera() {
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
        openCamera()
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
        val prefs = requireContext().getSharedPreferences("family_photos", android.content.Context.MODE_PRIVATE)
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
    
    private fun openGallery() {
        val photoLocations = com.example.familyapp.ui.camera.CameraFragment.getPhotoLocations(requireContext())
        
        if (photoLocations.isEmpty()) {
            AlertDialog.Builder(requireContext())
                .setTitle("📷 照片记录")
                .setMessage("暂无照片记录\n\n拍照时会自动保存照片\n请点击\"拍照记录\"开始")
                .setPositiveButton("确定", null)
                .show()
            return
        }
        
        // 创建照片列表对话框
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_photo_gallery, null)
        val rvPhotos = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.rv_photos)
        val tvPhotoCount = dialogView.findViewById<TextView>(R.id.tv_photo_count)
        
        tvPhotoCount.text = "共 ${photoLocations.size} 张照片"
        
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
        rvPhotos.layoutManager = androidx.recyclerview.widget.GridLayoutManager(requireContext(), 3)
        rvPhotos.adapter = PhotoGalleryAdapter(photoLocations, dateFormat)
        
        AlertDialog.Builder(requireContext())
            .setTitle("📷 照片记录")
            .setView(dialogView)
            .setPositiveButton("关闭", null)
            .show()
    }
    
    inner class PhotoGalleryAdapter(
        private val photos: List<PhotoLocation>,
        private val dateFormat: SimpleDateFormat
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<PhotoGalleryAdapter.ViewHolder>() {
        
        inner class ViewHolder(view: View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
            val ivThumbnail: android.widget.ImageView = view.findViewById(R.id.iv_thumbnail)
        }
        
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_photo_gallery, parent, false)
            return ViewHolder(view)
        }
        
        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val photo = photos[position]
            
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
                    activity?.runOnUiThread {
                        holder.ivThumbnail.setImageResource(R.drawable.ic_camera)
                    }
                }
            }.start()
            
            // 点击查看原图
            holder.itemView.setOnClickListener {
                showPhotoDetail(photo)
            }
        }
        
        override fun getItemCount() = photos.size
        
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
                    // URI可能已失效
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
                    
                    if (filePath != null) {
                        val file = java.io.File(filePath)
                        if (file.exists()) {
                            val options = android.graphics.BitmapFactory.Options()
                            options.inJustDecodeBounds = true
                            android.graphics.BitmapFactory.decodeFile(filePath, options)
                            
                            val scale = Math.max(1, Math.min(options.outWidth, options.outHeight) / 200)
                            
                            val options2 = android.graphics.BitmapFactory.Options()
                            options2.inSampleSize = scale
                            return android.graphics.BitmapFactory.decodeFile(filePath, options2)
                        }
                    }
                    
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
        
        private fun showPhotoDetail(photo: PhotoLocation) {
            val options = mutableListOf<String>()
            options.add("查看原图")
            if (photo.latitude != 0.0 && photo.longitude != 0.0) {
                options.add("在地图上查看位置")
            }
            
            AlertDialog.Builder(requireContext())
                .setTitle("照片详情")
                .setItems(options.toTypedArray()) { _, which ->
                    when (which) {
                        0 -> openImage(photo)
                        1 -> openPhotoLocationOnMap(photo)
                    }
                }
                .show()
        }
        
        private fun openImage(photo: PhotoLocation) {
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
                        // URI可能已失效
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
                                    // FileProvider失败
                                }
                            }
                        }
                        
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
                
                Toast.makeText(requireContext(), "找不到图片文件", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(requireContext(), "无法打开图片: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
        
        private fun openPhotoLocationOnMap(photo: PhotoLocation) {
            if (photo.latitude == 0.0 && photo.longitude == 0.0) {
                Toast.makeText(requireContext(), "该位置信息未记录", Toast.LENGTH_SHORT).show()
                return
            }
            
            try {
                val uri = Uri.parse("baidumap://map/marker?location=${photo.latitude},${photo.longitude}&title=拍照位置&src=FamilyApp")
                val intent = Intent(Intent.ACTION_VIEW, uri)
                startActivity(intent)
            } catch (e: Exception) {
                try {
                    val uri = Uri.parse("geo:${photo.latitude},${photo.longitude}?q=${photo.latitude},${photo.longitude}")
                    val intent = Intent(Intent.ACTION_VIEW, uri)
                    startActivity(intent)
                } catch (e2: Exception) {
                    Toast.makeText(requireContext(), "请安装地图应用", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    
    private fun showLocationList() {
        // 先获取最新位置
        getCurrentLocation()
        
        val relatives = com.example.familyapp.utils.RelativeManager.getRelatives(requireContext())
        val relativesWithLocation = relatives.filter { it.hasLocation() }
        
        if (relativesWithLocation.isEmpty()) {
            AlertDialog.Builder(requireContext())
                .setTitle("📍 位置分布")
                .setMessage("暂无关系位置记录\n\n请在关系网络页面为关系设置位置\n或通过拍照自动记录位置")
                .setPositiveButton("确定", null)
                .show()
            return
        }
        
        // 创建对话框布局
        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 16)
        }
        
        // 添加提示
        val tipView = TextView(requireContext()).apply {
            text = "💡 双指缩放可查看更详细的位置"
            textSize = 12f
            setTextColor(resources.getColor(R.color.gray_500, null))
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, 8)
        }
        layout.addView(tipView)
        
        // 添加雷达图
        val radarView = com.example.familyapp.ui.view.LocationRadarView(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                500
            )
            setData(relativesWithLocation, currentLatitude, currentLongitude)
        }
        layout.addView(radarView)
        
        // 添加图例
        val legendTitle = TextView(requireContext()).apply {
            text = "关系列表"
            textSize = 16f
            setTextColor(resources.getColor(R.color.purple_500, null))
            setPadding(0, 16, 0, 8)
        }
        layout.addView(legendTitle)
        
        // 添加关系列表
        val scrollView = android.widget.ScrollView(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                300
            )
        }
        
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
        }
        
        val colors = listOf(
            "#4CAF50", "#2196F3", "#FF9800", "#9C27B0",
            "#00BCD4", "#F44336", "#3F51B5", "#FF5722"
        )
        
        for ((index, relative) in relativesWithLocation.withIndex()) {
            val distance = if (currentLatitude != 0.0 && currentLongitude != 0.0) {
                val d = calculateDistance(currentLatitude, currentLongitude, relative.latitude, relative.longitude)
                if (d < 1000) "${d.toInt()}米" else String.format("%.1f公里", d / 1000)
            } else {
                "未知"
            }
            
            val itemView = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(8, 12, 8, 12)
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            
            val colorDot = View(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(24, 24).apply {
                    marginEnd = 12
                }
                val color = android.graphics.Color.parseColor(colors[index % colors.size])
                setBackgroundColor(color)
            }
            
            val infoLayout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            
            val nameView = TextView(requireContext()).apply {
                text = "${relative.relation} - ${relative.name}"
                textSize = 15f
                setTextColor(resources.getColor(R.color.gray_800, null))
            }
            
            val distanceView = TextView(requireContext()).apply {
                text = "📍 距离: $distance"
                textSize = 13f
                setTextColor(resources.getColor(R.color.gray_600, null))
            }
            
            infoLayout.addView(nameView)
            infoLayout.addView(distanceView)
            
            itemView.addView(colorDot)
            itemView.addView(infoLayout)
            
            itemView.setOnClickListener {
                openMapForRelative(relative)
            }
            
            container.addView(itemView)
            
            val divider = View(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1
                )
                setBackgroundColor(resources.getColor(R.color.gray_300, null))
            }
            container.addView(divider)
        }
        
        scrollView.addView(container)
        layout.addView(scrollView)
        
        // 提示信息
        if (currentLatitude == 0.0 && currentLongitude == 0.0) {
            val tipView = TextView(requireContext()).apply {
                text = "💡 提示：请在关系网络页面开启位置监控，以显示距离和方位"
                textSize = 12f
                setTextColor(resources.getColor(R.color.gray_500, null))
                setPadding(0, 8, 0, 0)
            }
            layout.addView(tipView)
        }
        
        AlertDialog.Builder(requireContext())
            .setTitle("📍 关系位置分布")
            .setView(layout)
            .setPositiveButton("关闭", null)
            .show()
    }
    
    private fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        return com.example.familyapp.utils.RelativeManager.calculateDistance(lat1, lon1, lat2, lon2)
    }
    
    private fun openMapForRelative(relative: com.example.familyapp.model.Relative) {
        if (!relative.hasLocation()) {
            Toast.makeText(requireContext(), "该关系未设置位置", Toast.LENGTH_SHORT).show()
            return
        }
        
        try {
            val uri = Uri.parse("baidumap://map/marker?location=${relative.latitude},${relative.longitude}&title=${relative.name}&src=FamilyApp")
            val intent = Intent(Intent.ACTION_VIEW, uri)
            startActivity(intent)
        } catch (e: Exception) {
            try {
                val uri = Uri.parse("geo:${relative.latitude},${relative.longitude}?q=${relative.latitude},${relative.longitude}(${relative.name})")
                val intent = Intent(Intent.ACTION_VIEW, uri)
                startActivity(intent)
            } catch (e2: Exception) {
                Toast.makeText(requireContext(), "请安装地图应用", Toast.LENGTH_SHORT).show()
            }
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
    
    private fun openBaiduMapWithLocation(location: PhotoLocation) {
        if (location.latitude == 0.0 && location.longitude == 0.0) {
            Toast.makeText(requireContext(), "该位置信息未记录", Toast.LENGTH_SHORT).show()
            return
        }
        
        try {
            // 将WGS84坐标转换为百度BD09坐标
            val (bdLat, bdLon) = wgs84ToBd09(location.latitude, location.longitude)
            
            val uri = Uri.parse("baidumap://map/marker?location=$bdLat,$bdLon&title=${location.fileName}&content=${if (location.relativeName.isNotEmpty()) location.relativeName else "拜年地点"}&src=拜年访友&coord_type=bd09ll")
            val intent = Intent(Intent.ACTION_VIEW, uri)
            startActivity(intent)
        } catch (e: Exception) {
            try {
                val marketUri = Uri.parse("market://details?id=com.baidu.BaiduMap")
                val marketIntent = Intent(Intent.ACTION_VIEW, marketUri)
                startActivity(marketIntent)
                Toast.makeText(requireContext(), "请先安装百度地图", Toast.LENGTH_SHORT).show()
            } catch (e2: Exception) {
                Toast.makeText(requireContext(), "请安装百度地图应用", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    private fun openBaiduMapWithAllLocations(locations: List<PhotoLocation>) {
        val validLocations = locations.filter { it.latitude != 0.0 && it.longitude != 0.0 }
        
        if (validLocations.isEmpty()) {
            Toast.makeText(requireContext(), "没有有效的位置信息", Toast.LENGTH_SHORT).show()
            return
        }
        
        try {
            var centerLat = 0.0
            var centerLon = 0.0
            for (loc in validLocations) {
                val (bdLat, bdLon) = wgs84ToBd09(loc.latitude, loc.longitude)
                centerLat += bdLat
                centerLon += bdLon
            }
            centerLat /= validLocations.size
            centerLon /= validLocations.size
            
            val uri = Uri.parse("baidumap://map/marker?location=$centerLat,$centerLon&title=拜年地点汇总&content=共${validLocations.size}个地点&src=拜年访友&coord_type=bd09ll")
            val intent = Intent(Intent.ACTION_VIEW, uri)
            startActivity(intent)
        } catch (e: Exception) {
            try {
                val marketUri = Uri.parse("market://details?id=com.baidu.BaiduMap")
                val marketIntent = Intent(Intent.ACTION_VIEW, marketUri)
                startActivity(marketIntent)
                Toast.makeText(requireContext(), "请先安装百度地图", Toast.LENGTH_SHORT).show()
            } catch (e2: Exception) {
                Toast.makeText(requireContext(), "请安装百度地图应用", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    private fun updateCounts() {
        val photoLocations = com.example.familyapp.ui.camera.CameraFragment.getPhotoLocations(requireContext())
        val relatives = com.example.familyapp.utils.RelativeManager.getRelatives(requireContext())
        
        tvPhotoCount.text = "${photoLocations.size}"
        tvLocationCount.text = "${photoLocations.count { it.latitude != 0.0 && it.longitude != 0.0 }}"
        tvNetworkCount.text = "${relatives.size}"
    }
}
