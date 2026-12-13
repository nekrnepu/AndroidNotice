package com.studydue.notice.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.studydue.notice.data.TaskStore
import com.studydue.notice.databinding.ActivityCourseSyncBinding

class CourseSyncActivity : AppCompatActivity() {
    private lateinit var binding: ActivityCourseSyncBinding
    private lateinit var store: TaskStore
    private lateinit var adapter: CourseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCourseSyncBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBarInsets.apply(binding.root)
        store = TaskStore(this)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        adapter = CourseAdapter { course, excluded ->
            store.setCourseExcluded(course.sourceKey, excluded)
            Snackbar.make(
                binding.root,
                if (excluded) "已排除“${course.name}”，旧事项已隐藏并停止提醒"
                else "已恢复“${course.name}”，下次同步会更新",
                Snackbar.LENGTH_SHORT
            ).show()
            refresh()
        }
        binding.courseList.layoutManager = LinearLayoutManager(this)
        binding.courseList.adapter = adapter
        binding.restoreAll.setOnClickListener {
            store.restoreAllCourses()
            Snackbar.make(binding.root, "已恢复全部课程同步", Snackbar.LENGTH_SHORT).show()
            refresh()
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) refresh()
    }

    private fun refresh() {
        val courses = store.courseCatalog()
        val excluded = store.excludedCourseKeys
        adapter.submitList(courses.map { CourseRow(it, it.sourceKey in excluded) })
        val excludedCount = courses.count { it.sourceKey in excluded }
        binding.courseCount.text = "${courses.size} 门课程 · $excludedCount 门已排除"
        binding.restoreAll.visibility = if (excluded.isEmpty()) View.GONE else View.VISIBLE
        binding.courseList.visibility = if (courses.isEmpty()) View.GONE else View.VISIBLE
        binding.emptyGroup.visibility = if (courses.isEmpty()) View.VISIBLE else View.GONE
    }
}
