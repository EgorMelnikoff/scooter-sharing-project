package edu.rutmiit.enterprise.scooter.service;

import edu.rutmiit.enterprise.scooter.api.*;
import edu.rutmiit.enterprise.scooter.domain.*;
import edu.rutmiit.enterprise.scooter.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

@Service
public class ScooterService {
 private final ParkingZoneRepository parkingZoneRepository;
 private final ScooterRepository scooterRepository;
 private final RideRepository rideRepository;
 private final RideStartedEvents events;
 public ScooterService(ParkingZoneRepository zones,ScooterRepository scooters,RideRepository rides,RideStartedEvents events){
  this.parkingZoneRepository=zones;this.scooterRepository=scooters;this.rideRepository=rides;this.events=events;
 }
 @Transactional public ParkingZoneResponse createParkingZone(CreateParkingZoneRequest request){
  ParkingZoneEntity zone=parkingZoneRepository.save(new ParkingZoneEntity(UUID.randomUUID(),request.name().trim()));
  return new ParkingZoneResponse(zone.getId(),zone.getName());
 }
 @Transactional(readOnly=true) public List<ParkingZoneResponse> parkingZones(){
  return parkingZoneRepository.findAll().stream().map(z->new ParkingZoneResponse(z.getId(),z.getName())).toList();
 }
 @Transactional public ScooterResponse createScooter(CreateScooterRequest request){
  if(scooterRepository.existsBySerialNumber(request.serialNumber()))throw new ApiException(HttpStatus.CONFLICT,"Самокат с таким серийным номером уже существует");
  ParkingZoneEntity zone=parkingZoneRepository.findById(request.parkingZoneId()).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Парковочная зона не найдена"));
  ScooterEntity scooter=scooterRepository.save(new ScooterEntity(UUID.randomUUID(),request.modelName().trim(),request.serialNumber(),zone,request.batteryLevel(),request.latitude(),request.longitude()));
  return toResponse(scooter);
 }
 @Transactional(readOnly=true) public List<ScooterResponse> scooters(){return scooterRepository.findAll().stream().map(this::toResponse).toList();}
 @Transactional(readOnly=true) public ScooterResponse scooter(UUID id){return toResponse(findScooter(id));}
 @Transactional public RideResponse startRide(String customerId,UUID scooterId){
  ScooterEntity scooter=findScooter(scooterId);
  if(scooter.getStatus()!=ScooterStatus.AVAILABLE)throw new ApiException(HttpStatus.CONFLICT,"Самокат сейчас недоступен");
  if(scooter.getBatteryLevel()<10)throw new ApiException(HttpStatus.CONFLICT,"Недостаточный заряд для аренды");
  scooter.markRented();
  RideEntity ride=rideRepository.save(new RideEntity(UUID.randomUUID(),customerId,scooter,Instant.now()));
  events.append(ride);
  return toRideResponse(ride);
 }
 @Transactional public RideResponse completeRide(String customerId,UUID rideId){
  RideEntity ride=rideRepository.findByIdAndCustomerId(rideId,customerId).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Поездка не найдена"));
  try{ride.complete(Instant.now());}catch(IllegalStateException ex){throw new ApiException(HttpStatus.CONFLICT,ex.getMessage());}
  return toRideResponse(ride);
 }
 @Transactional public ScooterResponse markForMaintenance(UUID scooterId){
  ScooterEntity scooter=findScooter(scooterId); try{scooter.markMaintenance();}catch(IllegalStateException ex){throw new ApiException(HttpStatus.CONFLICT,ex.getMessage());} return toResponse(scooter);
 }
 @Transactional public ScooterResponse releaseFromMaintenance(UUID scooterId){
  ScooterEntity scooter=findScooter(scooterId); if(scooter.getStatus()!=ScooterStatus.MAINTENANCE)throw new ApiException(HttpStatus.CONFLICT,"Самокат не находится на обслуживании"); scooter.markAvailable(); return toResponse(scooter);
 }
 @Transactional(readOnly=true) public List<RideResponse> myRides(String customerId){
  return rideRepository.findByCustomerIdOrderByStartedAtDesc(customerId).stream().map(this::toRideResponse).toList();
 }
 @Transactional(readOnly=true) public RecommendationRequest recommendationRequest(UUID selectedId){
  ScooterEntity selected=findScooter(selectedId);
  List<RecommendationRequest.Candidate> candidates=scooterRepository.findAll().stream()
   .filter(s->!s.getId().equals(selectedId)&&s.getStatus()==ScooterStatus.AVAILABLE&&s.getBatteryLevel()>=20)
   .map(s->new RecommendationRequest.Candidate(s.getId(),s.getModelName(),s.getBatteryLevel(),(int)Math.round(distanceMeters(selected.getLatitude(),selected.getLongitude(),s.getLatitude(),s.getLongitude()))))
   .filter(c->c.distanceMeters()<=3000).toList();
  return new RecommendationRequest(selectedId,candidates);
 }
 private static double distanceMeters(double lat1,double lon1,double lat2,double lon2){
  double earth=6371000.0,dLat=Math.toRadians(lat2-lat1),dLon=Math.toRadians(lon2-lon1);
  double a=Math.sin(dLat/2)*Math.sin(dLat/2)+Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))*Math.sin(dLon/2)*Math.sin(dLon/2);
  return earth*2*Math.atan2(Math.sqrt(a),Math.sqrt(1-a));
 }
 private ScooterEntity findScooter(UUID id){return scooterRepository.findById(id).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Самокат не найден"));}
 private ScooterResponse toResponse(ScooterEntity s){return new ScooterResponse(s.getId(),s.getModelName(),s.getSerialNumber(),s.getParkingZone().getId(),s.getParkingZone().getName(),s.getBatteryLevel(),s.getLatitude(),s.getLongitude(),s.getStatus());}
 private RideResponse toRideResponse(RideEntity r){return new RideResponse(r.getId(),r.getScooter().getId(),r.getCustomerId(),r.getStartedAt(),r.getCompletedAt(),r.getStatus());}
}
