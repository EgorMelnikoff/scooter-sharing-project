package edu.rutmiit.enterprise.scooter.service;
import edu.rutmiit.enterprise.scooter.api.*;
import org.slf4j.*; import org.springframework.context.annotation.Profile; import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.*; import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.stereotype.Service; import org.springframework.web.client.*; import java.util.UUID;
@Service @Profile("!session-auth")
public class RecommendationClient {
 private static final Logger log=LoggerFactory.getLogger(RecommendationClient.class);
 private final RestClient rest; private final RecommendationProtection protection; private final OAuth2AuthorizedClientManager clients;
 public RecommendationClient(RestClient rest,RecommendationProtection protection,OAuth2AuthorizedClientManager clients){this.rest=rest;this.protection=protection;this.clients=clients;}
 public RecommendationResponse recommend(RecommendationRequest request){
  UUID scooterId=request.scooterId(); log.info("Calling recommendation-service scooterId={}",scooterId);
  try{
   var client=clients.authorize(OAuth2AuthorizeRequest.withClientRegistrationId("recommendation").principal("scooter-service").build());
   if(client==null)throw new ApiException(HttpStatus.BAD_GATEWAY,"Не удалось получить сервисную идентичность");
   return protection.execute(scooterId,()->{
    var response=rest.post().uri("/internal/recommendations").headers(h->h.setBearerAuth(client.getAccessToken().getTokenValue()))
      .body(request).retrieve().body(RecommendationPayload.class);
    if(response==null||!scooterId.equals(response.scooterId()))throw new ApiException(HttpStatus.BAD_GATEWAY,"Некорректный ответ сервиса рекомендаций");
    return new RecommendationResponse(response.scooterId(),response.recommendations());
   });
  }catch(TimeBudget.Exhausted e){throw new ApiException(HttpStatus.GATEWAY_TIMEOUT,e.getMessage());}
   catch(RestClientException|OAuth2AuthorizationException e){String result=HttpFailures.result(e);log.atWarn().addKeyValue("event","recommendation.unavailable").addKeyValue("outcome",result).log("Рекомендации недоступны");throw new ApiException(result.equals("timeout")?HttpStatus.GATEWAY_TIMEOUT:HttpStatus.BAD_GATEWAY,"Сервис рекомендаций недоступен; причина: "+result);}
 }
}
