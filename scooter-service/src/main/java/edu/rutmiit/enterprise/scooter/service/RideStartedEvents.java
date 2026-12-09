package edu.rutmiit.enterprise.scooter.service;
import edu.rutmiit.enterprise.events.*;
import edu.rutmiit.enterprise.scooter.domain.*;
import edu.rutmiit.enterprise.scooter.repository.OutboxEventRepository;
import io.micrometer.tracing.Tracer;
import org.slf4j.MDC; import org.springframework.stereotype.Component; import org.springframework.transaction.annotation.*;
import tools.jackson.databind.ObjectMapper; import java.time.Instant; import java.util.Map; import java.util.UUID;
@Component
public class RideStartedEvents {
 private final OutboxEventRepository outbox; private final ObjectMapper json; private final Tracer tracer;
 public RideStartedEvents(OutboxEventRepository outbox,ObjectMapper json,Tracer tracer){this.outbox=outbox;this.json=json;this.tracer=tracer;}
 @Transactional(propagation=Propagation.MANDATORY)
 public void append(RideEntity ride){
  String requestId=MDC.get("requestId"); if(requestId==null)requestId=UUID.randomUUID().toString(); String sourceTrace=null;
  if(tracer.currentSpan()!=null){var c=tracer.currentSpan().context();sourceTrace="00-"+c.traceId()+"-"+c.spanId()+(Boolean.TRUE.equals(c.sampled())?"-01":"-00");}
  Instant now=Instant.now(); ScooterEntity scooter=ride.getScooter();
  EventEnvelope event=new EventEnvelope(UUID.randomUUID(),EventTypes.RIDE_STARTED,"1.0",now,"ride/"+ride.getId(),requestId,sourceTrace,
   Map.of("rideId",ride.getId().toString(),"scooterId",scooter.getId().toString(),"customerId",ride.getCustomerId(),"startedAt",ride.getStartedAt().toString()));
  outbox.save(new OutboxEventEntity(event.eventId(),event.eventType(),event.eventType(),json.writeValueAsString(event),now));
 }
}
