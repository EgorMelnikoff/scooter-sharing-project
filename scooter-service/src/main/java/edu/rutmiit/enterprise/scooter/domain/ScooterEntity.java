package edu.rutmiit.enterprise.scooter.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "scooters")
public class ScooterEntity {
    @Id private UUID id;
    @Column(nullable = false, length = 120) private String modelName;
    @Column(nullable = false, unique = true, length = 32) private String serialNumber;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parking_zone_id", nullable = false) private ParkingZoneEntity parkingZone;
    @Column(name = "battery_level", nullable = false) private Integer batteryLevel;
    @Column(nullable = false) private double latitude;
    @Column(nullable = false) private double longitude;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private ScooterStatus status;
    @Version private long version;

    protected ScooterEntity() {}
    public ScooterEntity(UUID id, String modelName, String serialNumber, ParkingZoneEntity parkingZone,
                         Integer batteryLevel, double latitude, double longitude) {
        this.id=id; this.modelName=modelName; this.serialNumber=serialNumber; this.parkingZone=parkingZone;
        this.batteryLevel=batteryLevel; this.latitude=latitude; this.longitude=longitude;
        this.status=ScooterStatus.AVAILABLE;
    }
    public UUID getId(){return id;}
    public String getModelName(){return modelName;}
    public String getSerialNumber(){return serialNumber;}
    public ParkingZoneEntity getParkingZone(){return parkingZone;}
    public Integer getBatteryLevel(){return batteryLevel;}
    public double getLatitude(){return latitude;}
    public double getLongitude(){return longitude;}
    public ScooterStatus getStatus(){return status;}
    public long getVersion(){return version;}
    public void markRented(){ if(status!=ScooterStatus.AVAILABLE) throw new IllegalStateException("Самокат недоступен"); status=ScooterStatus.RENTED; }
    public void markAvailable(){ status=ScooterStatus.AVAILABLE; }
    public void markMaintenance(){ if(status==ScooterStatus.RENTED) throw new IllegalStateException("Нельзя отправить в обслуживание самокат с активной поездкой"); status=ScooterStatus.MAINTENANCE; }
}
