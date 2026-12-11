package no.vegvesen.ixn.federation.routing.schedule;

import no.vegvesen.ixn.federation.routing.RoutingConfigurer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class NeighbourMatchScheduler {

    private final RoutingConfigurer routingConfigurer;

    public NeighbourMatchScheduler(RoutingConfigurer routingConfigurer) {
        this.routingConfigurer = routingConfigurer;
    }

    @Scheduled(fixedRateString = "${routing-configurer.match-update-interval}", initialDelayString = "${routing-configurer.local-subscription-initial-delay}")
    public void createMatches() {
        routingConfigurer.createMatches();
    }

    @Scheduled(fixedRateString = "${create-bindings-subscriptions-exchange.interval}")
    public void createBindingsWithMatches() {
        routingConfigurer.createBindingsWithMatches();
    }

    @Scheduled(fixedRateString = "${routing-configurer.match-update-interval}", initialDelayString = "${routing-configurer.local-subscription-initial-delay}")
    public void syncMatchesToDelete() {
        routingConfigurer.syncMatchesToDelete();
    }
}
