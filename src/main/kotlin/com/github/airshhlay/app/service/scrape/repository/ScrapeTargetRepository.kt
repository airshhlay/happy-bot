package com.github.airshhlay.app.service.scrape.repository

import org.springframework.data.repository.CrudRepository
import org.springframework.stereotype.Repository

interface ScrapeTargetRepository : CrudRepository<ScrapeTarget, Long>