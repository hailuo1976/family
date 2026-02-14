package com.example.familyapp.ui.settings

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.familyapp.R

class SettingsFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val root = inflater.inflate(R.layout.fragment_settings, container, false)
        
        setupSettingsItems(root)
        
        return root
    }
    
    private fun setupSettingsItems(root: View) {
        val container = root.findViewById<LinearLayout>(R.id.settings_container)
        
        val settings = listOf(
            SettingItem("个人信息", "编辑您的个人资料") { showPersonalInfo() },
            SettingItem("数据管理", "导出或导入数据") { showDataManagement() },
            SettingItem("关于应用", "版本 1.0.0") { showAbout() }
        )
        
        for (setting in settings) {
            val itemView = createSettingItem(setting)
            container.addView(itemView)
        }
    }
    
    private fun createSettingItem(setting: SettingItem): View {
        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 24, 32, 24)
            setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener { setting.onClick() }
        }
        
        val titleView = TextView(requireContext()).apply {
            text = setting.title
            textSize = 18f
            setTextColor(resources.getColor(R.color.gray_900, null))
        }
        
        val descView = TextView(requireContext()).apply {
            text = setting.description
            textSize = 14f
            setTextColor(resources.getColor(R.color.gray_600, null))
        }
        
        layout.addView(titleView)
        layout.addView(descView)
        
        return layout
    }
    
    private fun showPersonalInfo() {
        AlertDialog.Builder(requireContext())
            .setTitle("个人信息")
            .setMessage("您可以在这里编辑个人资料\n\n功能开发中...")
            .setPositiveButton("确定", null)
            .show()
    }
    
    private fun showDataManagement() {
        val options = arrayOf("导出数据", "导入数据", "清除所有数据")
        AlertDialog.Builder(requireContext())
            .setTitle("数据管理")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> Toast.makeText(requireContext(), "导出功能开发中...", Toast.LENGTH_SHORT).show()
                    1 -> Toast.makeText(requireContext(), "导入功能开发中...", Toast.LENGTH_SHORT).show()
                    2 -> showClearDataConfirm()
                }
            }
            .show()
    }
    
    private fun showClearDataConfirm() {
        AlertDialog.Builder(requireContext())
            .setTitle("⚠️ 清除数据")
            .setMessage("确定要清除所有数据吗？\n\n将清除：\n• 所有照片记录\n• 所有位置信息\n• 所有亲戚关系\n\n此操作不可恢复！")
            .setPositiveButton("清除") { _, _ ->
                clearAllData()
            }
            .setNegativeButton("取消", null)
            .show()
    }
    
    private fun clearAllData() {
        try {
            // 清除照片和位置数据
            val photosPrefs = requireContext().getSharedPreferences("family_photos", android.content.Context.MODE_PRIVATE)
            photosPrefs.edit().clear().apply()
            
            // 清除亲戚数据
            val relativesPrefs = requireContext().getSharedPreferences("family_relatives", android.content.Context.MODE_PRIVATE)
            relativesPrefs.edit().clear().apply()
            
            Toast.makeText(requireContext(), "✅ 所有数据已清除", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "清除数据失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun showAbout() {
        AlertDialog.Builder(requireContext())
            .setTitle("关于拜年访友")
            .setMessage("版本: 1.0.0\n\n这是一款帮助您记录春节拜年过程的应用。\n\n功能:\n• 拍照记录\n• 位置记录\n• 亲戚关系网络")
            .setPositiveButton("确定", null)
            .show()
    }
    
    data class SettingItem(
        val title: String,
        val description: String,
        val onClick: () -> Unit
    )
}
