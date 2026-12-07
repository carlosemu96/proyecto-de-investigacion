package com.grupone.maintenance.repository;

import com.grupone.maintenance.model.CustomerNotification;
import com.grupone.maintenance.model.NotificationStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface CustomerNotificationRepository extends MongoRepository<CustomerNotification, String> {

    /** Hay un aviso con esa clave (el campo es una lista: Mongo compara contra cada elemento). */
    boolean existsByDedupKeysAndStatusIn(String dedupKey, Collection<NotificationStatus> statuses);

    List<CustomerNotification> findByVehicleId(String vehicleId);

    void deleteByVehicleIdIn(Collection<String> vehicleIds);
}
