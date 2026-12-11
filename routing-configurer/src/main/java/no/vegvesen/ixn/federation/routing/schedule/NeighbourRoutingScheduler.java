package no.vegvesen.ixn.federation.routing.schedule;

import no.vegvesen.ixn.federation.routing.RoutingConfigurer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class NeighbourRoutingScheduler {

    private final RoutingConfigurer routingConfigurer;

    public NeighbourRoutingScheduler(RoutingConfigurer routingConfigurer) {
        this.routingConfigurer = routingConfigurer;
    }

    @Scheduled(fixedRateString = "${routing-configurer.interval}")
    public void reconcileNeighbourRouting() {
        routingConfigurer.checkForNeighboursToSetupRoutingFor();
    }

    @Scheduled(fixedRateString = "${create-subscriptions-exchange.interval}")
    public void setUpSubscriptionExchanges() {
        routingConfigurer.setUpSubscriptionExchanges();
    }

    @Scheduled(fixedRateString = "${tear-down-subscriptions-exchange.interval}")
    public void tearDownSubscriptionExchanges() {
        routingConfigurer.tearDownSubscriptionExchanges();
    }
}
