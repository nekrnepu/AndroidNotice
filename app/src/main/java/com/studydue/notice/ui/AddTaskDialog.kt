package com.studydue.notice.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.studydue.notice.data.TaskItem
import com.studydue.notice.data.TaskKind
import com.studydue.notice.data.TaskStore
import com.studydue.notice.data.stableTaskId
import com.studydue.notice.databinding.DialogAddTaskBinding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object AddTaskDialog {
    fun show(activity: AppCompatActivity) {
        val binding = DialogAddTaskBinding.inflate(activity.layoutInflater)
        val calendar = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 18)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        val dateFormat = SimpleDateFormat("yyyy年M月d日", Locale.CHINA)
        val timeFormat = SimpleDateFormat("HH:mm", Locale.CHINA)
        fun updateButtons() {
            binding.dateButton.text = dateFormat.format(calendar.time)
            binding.timeButton.text = timeFormat.format(calendar.time)
        }
        updateButtons()
        binding.dateButton.setOnClickListener {
            DatePickerDialog(activity, { _, year, month, day ->
                calendar.set(year, month, day)
                updateButtons()
            }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
        }
        binding.timeButton.setOnClickListener {
            TimePickerDialog(activity, { _, hour, minute ->
                calendar.set(Calendar.HOUR_OF_DAY, hour)
                calendar.set(Calendar.MINUTE, minute)
                updateButtons()
            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).show()
        }
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle("添加截止事项")
            .setView(binding.root)
            .setNegativeButton("取消", null)
            .setPositiveButton("添加", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = binding.titleInput.text?.toString()?.trim().orEmpty()
                val course = binding.courseInput.text?.toString()?.trim().orEmpty()
                binding.titleLayout.error = if (title.isEmpty()) "请输入事项名称" else null
                binding.courseLayout.error = if (course.isEmpty()) "请输入课程或分类" else null
                if (title.isEmpty() || course.isEmpty()) return@setOnClickListener
                val kind = if (binding.kindExam.isChecked) TaskKind.EXAM else TaskKind.HOMEWORK
                TaskStore(activity).upsertManual(
                    TaskItem(
                        id = stableTaskId("MANUAL", System.currentTimeMillis().toString(), title),
                        kind = kind,
                        course = course,
                        title = title,
                        status = "手动添加",
                        deadline = calendar.timeInMillis,
                        sourceKey = "manual"
                    )
                )
                dialog.dismiss()
            }
        }
        dialog.show()
    }
}
