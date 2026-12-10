package no.vegvesen.ixn.federation.routing.schedule;

import no.vegvesen.ixn.federation.routing.ServiceProviderRouter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ServiceProviderRoutingSchedulerTest {

    private ServiceProviderRouter serviceProviderRouter;
    private ServiceProviderRoutingScheduler scheduler;

    @BeforeEach
    void setUp() {
        serviceProviderRouter = mock(ServiceProviderRouter.class);
        scheduler = new ServiceProviderRoutingScheduler(serviceProviderRouter);
    }

    @Test
    void delegatesServiceProviderReconciliation() {
        scheduler.reconcileServiceProviders();

        verify(serviceProviderRouter).checkForServiceProvidersToSetupRoutingFor();
    }

    @Test
    void delegatesOutgoingMatchCreation() {
        scheduler.createOutgoingMatches();

        verify(serviceProviderRouter).createOutgoingMatches();
    }

    @Test
    void delegatesOutgoingMatchTeardownUpdate() {
        scheduler.updateOutgoingMatchesToTearDown();

        verify(serviceProviderRouter).updateOutgoingMatchesToTearDown();
    }
}
