package no.vegvesen.ixn.federation.routing.schedule;

import no.vegvesen.ixn.federation.routing.RoutingConfigurer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class NeighbourMatchSchedulerTest {

    private RoutingConfigurer routingConfigurer;
    private NeighbourMatchScheduler scheduler;

    @BeforeEach
    void setUp() {
        routingConfigurer = mock(RoutingConfigurer.class);
        scheduler = new NeighbourMatchScheduler(routingConfigurer);
    }

    @Test
    void delegatesMatchCreation() {
        scheduler.createMatches();

        verify(routingConfigurer).createMatches();
    }

    @Test
    void delegatesBindingCreation() {
        scheduler.createBindingsWithMatches();

        verify(routingConfigurer).createBindingsWithMatches();
    }

    @Test
    void delegatesMatchDeletion() {
        scheduler.syncMatchesToDelete();

        verify(routingConfigurer).syncMatchesToDelete();
    }
}
