package com.gezgin.common.settings;

import org.springframework.data.jpa.repository.JpaRepository;

interface AppConfigRepository extends JpaRepository<AppConfigEntry, String> {}
