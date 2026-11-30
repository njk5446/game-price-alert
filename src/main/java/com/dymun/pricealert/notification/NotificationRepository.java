package com.dymun.pricealert.notification;

import com.dymun.pricealert.watchlist.Watchlist;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
}
