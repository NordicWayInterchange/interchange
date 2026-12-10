package no.vegvesen.ixn.federation.routing.schedule;

import no.vegvesen.ixn.federation.routing.ServiceProviderRouter;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ServiceProviderRoutingScheduler {

    private final ServiceProviderRouter serviceProviderRouter;

    public ServiceProviderRoutingScheduler(ServiceProviderRouter serviceProviderRouter) {
        this.serviceProviderRouter = serviceProviderRouter;
    }

    @Scheduled(fixedRateString = "${service-provider-router.interval}")
    public void reconcileServiceProviders() {
        serviceProviderRouter.checkForServiceProvidersToSetupRoutingFor();
    }

    @Scheduled(fixedRateString = "${routing-configurer.match-update-interval}", initialDelayString = "${routing-configurer.local-subscription-initial-delay}")
    public void createOutgoingMatches() {
        serviceProviderRouter.createOutgoingMatches();
    }

    @Scheduled(fixedRateString = "${routing-configurer.match-update-interval}", initialDelayString = "${routing-configurer.local-subscription-initial-delay}")
    public void updateOutgoingMatchesToTearDown() {
        serviceProviderRouter.updateOutgoingMatchesToTearDown();
    }
}
