package com.studydue.notice.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.view.View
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
    fun show(activity: AppCompatActivity, existing: TaskItem? = null) {
        require(existing == null || (existing.kind == TaskKind.SCHEDULE && existing.sourceKey == "manual")) {
            "Only manually created schedules can be edited"
        }
        val binding = DialogAddTaskBinding.inflate(activity.layoutInflater)
        val calendar = Calendar.getInstance().apply {
            if (existing?.deadline != null) {
                timeInMillis = existing.deadline
            } else {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 18)
                set(Calendar.MINUTE, 0)
            }
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        binding.titleInput.setText(existing?.title.orEmpty())
        binding.courseInput.setText(existing?.course.orEmpty())
        binding.detailsInput.setText(existing?.details.orEmpty())
        if (existing != null) {
            binding.kindSchedule.isChecked = true
            binding.kindGroup.visibility = View.GONE
            binding.courseLayout.hint = "分类（可选，默认个人日程）"
        }

        val dateFormat = SimpleDateFormat("yyyy年M月d日", Locale.CHINA)
        val timeFormat = SimpleDateFormat("HH:mm", Locale.CHINA)
        fun updateButtons() {
            binding.dateButton.text = dateFormat.format(calendar.time)
            binding.timeButton.text = timeFormat.format(calendar.time)
        }
        updateButtons()
        binding.kindSchedule.setOnCheckedChangeListener { _, checked ->
            binding.courseLayout.hint = if (checked) "分类（可选，默认个人日程）" else "课程或分类"
            if (checked) binding.courseLayout.error = null
        }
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
            .setTitle(if (existing == null) "添加截止事项" else "编辑日程")
            .setView(binding.root)
            .setNegativeButton("取消", null)
            .setPositiveButton(if (existing == null) "添加" else "保存", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = binding.titleInput.text?.toString()?.trim().orEmpty()
                val kind = when {
                    existing != null || binding.kindSchedule.isChecked -> TaskKind.SCHEDULE
                    binding.kindExam.isChecked -> TaskKind.EXAM
                    else -> TaskKind.HOMEWORK
                }
                val course = binding.courseInput.text?.toString()?.trim().orEmpty()
                    .ifEmpty { if (kind == TaskKind.SCHEDULE) "个人日程" else "" }
                val details = binding.detailsInput.text?.toString()?.trim().orEmpty()
                binding.titleLayout.error = if (title.isEmpty()) "请输入事项名称" else null
                binding.courseLayout.error = if (course.isEmpty()) "请输入课程或分类" else null
                if (title.isEmpty() || course.isEmpty()) return@setOnClickListener
                val task = existing?.copy(
                    course = course,
                    title = title,
                    deadline = calendar.timeInMillis,
                    details = details
                ) ?: TaskItem(
                    id = stableTaskId("MANUAL", System.currentTimeMillis().toString(), title),
                    kind = kind,
                    course = course,
                    title = title,
                    status = "手动添加",
                    deadline = calendar.timeInMillis,
                    sourceKey = "manual",
                    details = details
                )
                TaskStore(activity).upsertManual(task)
                dialog.dismiss()
            }
        }
        dialog.show()
    }
}
