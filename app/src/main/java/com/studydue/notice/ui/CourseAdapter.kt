package com.studydue.notice.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.studydue.notice.data.Course
import com.studydue.notice.databinding.ItemCourseSyncBinding

data class CourseRow(
    val course: Course,
    val excluded: Boolean
)

class CourseAdapter(
    private val onChanged: (Course, Boolean) -> Unit
) : ListAdapter<CourseRow, CourseAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemCourseSyncBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(
        private val binding: ItemCourseSyncBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: CourseRow) {
            binding.courseName.text = row.course.name
            binding.courseTeacher.text = row.course.teacher.ifBlank { "学习通课程" }
            binding.courseState.text = if (row.excluded) "已排除" else "同步中"
            binding.courseSwitch.setOnCheckedChangeListener(null)
            binding.courseSwitch.isChecked = !row.excluded
            binding.courseSwitch.contentDescription = "同步${row.course.name}"
            binding.courseSwitch.setOnCheckedChangeListener { _, checked ->
                onChanged(row.course, !checked)
            }
        }
    }

    private object Diff : DiffUtil.ItemCallback<CourseRow>() {
        override fun areItemsTheSame(oldItem: CourseRow, newItem: CourseRow): Boolean =
            oldItem.course.sourceKey == newItem.course.sourceKey

        override fun areContentsTheSame(oldItem: CourseRow, newItem: CourseRow): Boolean =
            oldItem == newItem
    }
}
