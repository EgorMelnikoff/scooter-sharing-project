package edu.rutmiit.enterprise.scooter.domain;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="rides")
public class RideEntity {
 @Id private UUID id;
 @Column(name="customer_id",nullable=false,length=200) private String customerId;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="scooter_id",nullable=false) private ScooterEntity scooter;
 @Column(name="started_at",nullable=false) private Instant startedAt;
 @Column(name="completed_at") private Instant completedAt;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=24) private RideStatus status;
 @Version private long version;
 protected RideEntity(){}
 public RideEntity(UUID id,String customerId,ScooterEntity scooter,Instant startedAt){this.id=id;this.customerId=customerId;this.scooter=scooter;this.startedAt=startedAt;this.status=RideStatus.ACTIVE;}
 public UUID getId(){return id;} public String getCustomerId(){return customerId;} public ScooterEntity getScooter(){return scooter;}
 public Instant getStartedAt(){return startedAt;} public Instant getCompletedAt(){return completedAt;} public RideStatus getStatus(){return status;}
 public void complete(Instant at){if(status!=RideStatus.ACTIVE)throw new IllegalStateException("Поездка уже завершена");status=RideStatus.COMPLETED;completedAt=at;scooter.markAvailable();}
}
