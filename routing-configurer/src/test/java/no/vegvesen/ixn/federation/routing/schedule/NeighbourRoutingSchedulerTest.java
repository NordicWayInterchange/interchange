package no.vegvesen.ixn.federation.routing.schedule;

import no.vegvesen.ixn.federation.routing.RoutingConfigurer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class NeighbourRoutingSchedulerTest {

    private RoutingConfigurer routingConfigurer;
    private NeighbourRoutingScheduler scheduler;

    @BeforeEach
    void setUp() {
        routingConfigurer = mock(RoutingConfigurer.class);
        scheduler = new NeighbourRoutingScheduler(routingConfigurer);
    }

    @Test
    void delegatesNeighbourRoutingReconciliation() {
        scheduler.reconcileNeighbourRouting();

        verify(routingConfigurer).checkForNeighboursToSetupRoutingFor();
    }

    @Test
    void delegatesSubscriptionExchangeSetup() {
        scheduler.setUpSubscriptionExchanges();

        verify(routingConfigurer).setUpSubscriptionExchanges();
    }

    @Test
    void delegatesSubscriptionExchangeTeardown() {
        scheduler.tearDownSubscriptionExchanges();

        verify(routingConfigurer).tearDownSubscriptionExchanges();
    }
}
