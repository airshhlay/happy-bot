package com.github.airshhlay.app.service.booking.repository

import org.springframework.data.repository.CrudRepository

interface ClassScheduleRepository : CrudRepository<ClassSchedule, Long> {
    fun findClassSchedulesByActive(isActive: Boolean): List<ClassSchedule>
}