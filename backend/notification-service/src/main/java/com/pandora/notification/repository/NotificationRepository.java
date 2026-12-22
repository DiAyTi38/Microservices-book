package com.pandora.notification.repository;

import com.pandora.notification.entity.Notification;
import com.pandora.notification.enums.NotificationChannel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long>, JpaSpecificationExecutor<Notification> {

    Optional<Notification> findByDedupKey(String dedupKey);

    long countByPatronIdAndChannelInAndReadFalse(Long patronId, Collection<NotificationChannel> channels);

    @Modifying
    @Query("UPDATE Notification n SET n.read = true WHERE n.patronId = :patronId AND n.channel IN :channels AND n.read = false")
    int markAllAsReadByPatronId(@Param("patronId") Long patronId, @Param("channels") Collection<NotificationChannel> channels);
}
