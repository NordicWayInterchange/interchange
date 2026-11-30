package no.vegvesen.ixn.federation;

import no.vegvesen.ixn.federation.model.*;
import no.vegvesen.ixn.federation.properties.InterchangeNodeProperties;
import no.vegvesen.ixn.federation.qpid.*;
import no.vegvesen.ixn.federation.qpid.Queue;
import no.vegvesen.ixn.federation.repository.PrivateChannelRepository;
import no.vegvesen.ixn.federation.repository.ServiceProviderRepository;
import no.vegvesen.ixn.federation.routing.ServiceProviderRouter;
import no.vegvesen.ixn.federation.service.OutgoingMatchDiscoveryService;
import no.vegvesen.ixn.federation.service.routing.localdelivery.LocalDeliveryService;
import no.vegvesen.ixn.federation.service.routing.localsubscription.LocalSubscriptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ServiceProviderRouterTest {

    private final PrivateChannelRepository repository = mock(PrivateChannelRepository.class);
    private final QpidClient client = mock(QpidClient.class);
    private final List<PrivateChannel> channels = new ArrayList<>();
    private final QpidDelta delta = new QpidDelta(List.of(), List.of());
    private final ServiceProvider owner = new ServiceProvider("owner");
    private final ServiceProviderRouter router = new ServiceProviderRouter(
            mock(ServiceProviderRepository.class), repository, client,
            mock(LocalSubscriptionService.class), mock(InterchangeNodeProperties.class),
            mock(LocalDeliveryService.class), mock(OutgoingMatchDiscoveryService.class));
    private VirtualHostAccessController acl;

    @BeforeEach
    void setUp() {
        acl = new VirtualHostAccessController("acl", List.of(
                new AclRule("ALL", "ALL", "DENY", "ALL", Map.of())));
        when(repository.findAllByServiceProviderName(anyString())).thenAnswer(invocation ->
                channels.stream().filter(channel -> channel.getServiceProviderName().equals(invocation.getArgument(0))).toList());
        when(repository.findAllByPeerName(anyString())).thenAnswer(invocation ->
                channels.stream().filter(channel -> channel.getPeers().stream()
                        .anyMatch(peer -> peer.getName().equals(invocation.getArgument(0)))).toList());
        when(client.addPrivateChannelMemberToGroup(anyString())).thenAnswer(invocation ->
                new PrivateChannelMember(invocation.getArgument(0)));
        when(client.createNonDestructiveQueue(anyString())).thenAnswer(invocation ->
                new Queue(invocation.getArgument(0)));
        when(client.getQpidAcl()).thenAnswer(invocation ->
                new VirtualHostAccessController(acl.getId(), acl.getRules()));
        doAnswer(invocation -> {
            acl = invocation.getArgument(0);
            return null;
        }).when(client).postQpidAcl(any());
    }

    @Test
    void deleteBeforeCreationDoesNotAddGroupMembersOrCreateQueue() {
        PrivateChannel channel = channel("queue", PrivateChannelStatus.TEAR_DOWN, new Peer("peer"));
        router.syncPrivateChannels(owner, delta);
        verify(client, never()).addPrivateChannelMemberToGroup(anyString());
        verify(client, never()).createNonDestructiveQueue(anyString());
        verify(client, never()).removeQueue(any());
        verify(repository).delete(channel);
    }

    @Test
    void requestedChannelDoesNotResurrectPeerMarkedForRemoval() {
        Peer peer = new Peer("peer");
        peer.setStatus(PeerStatus.TEAR_DOWN);
        PrivateChannel channel = channel("queue", PrivateChannelStatus.REQUESTED, peer);
        router.syncPrivateChannels(owner, delta);
        assertThat(channel.getPeers()).isEmpty();
        verify(client, never()).addPrivateChannelMemberToGroup("peer");
        assertThat(acl.containsRule(VirtualHostAccessController.createQueueReadAccessRule("peer", "queue"))).isFalse();
    }

    @Test
    void failedAclGetDoesNotChangeOrDeleteChannel() {
        PrivateChannel channel = channel("queue", PrivateChannelStatus.TEAR_DOWN, new Peer("peer"));
        addMembers("owner", "peer");
        HttpServerErrorException failure = new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR);
        when(client.getQpidAcl()).thenThrow(failure);
        assertThatThrownBy(() -> router.syncPrivateChannels(owner, delta)).isSameAs(failure);
        assertThat(channel.getLastUpdated()).isNull();
        assertThat(delta.findByPrivateChannelUserName("owner")).isNotNull();
        assertThat(delta.findByPrivateChannelUserName("peer")).isNotNull();
        verify(client, never()).removePrivateChannelMemberFromGroup(any());
        verify(repository, never()).save(any());
        verify(repository, never()).delete(any());
    }

    @Test
    void failedAclPostDoesNotMarkRequestedPeerCreatedAndCanBeRetried() {
        Peer peer = new Peer("peer");
        PrivateChannel channel = channel("queue", PrivateChannelStatus.CREATED, peer);
        addMembers("owner");
        HttpServerErrorException failure = new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR);
        doThrow(failure).doAnswer(invocation -> {
            acl = invocation.getArgument(0);
            return null;
        }).when(client).postQpidAcl(any());

        assertThatThrownBy(() -> router.syncPrivateChannels(owner, delta)).isSameAs(failure);
        assertThat(peer.getStatus()).isEqualTo(PeerStatus.REQUESTED);
        verify(repository, never()).save(any());

        router.syncPrivateChannels(owner, delta);
        assertThat(peer.getStatus()).isEqualTo(PeerStatus.CREATED);
        assertThat(channel.getLastUpdated()).isNotNull();
        assertThat(acl.containsRule(VirtualHostAccessController.createQueueReadAccessRule("peer", "queue"))).isTrue();
    }

    @Test
    void failedCreationAclPostLeavesChannelAndPeersRequested() {
        Peer peer = new Peer("peer");
        PrivateChannel channel = channel("queue", PrivateChannelStatus.REQUESTED, peer);
        doThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR)).when(client).postQpidAcl(any());
        assertThatThrownBy(() -> router.syncPrivateChannels(owner, delta)).isInstanceOf(HttpServerErrorException.class);
        assertThat(channel.getStatus()).isEqualTo(PrivateChannelStatus.REQUESTED);
        assertThat(peer.getStatus()).isEqualTo(PeerStatus.REQUESTED);
        verify(repository, never()).save(any());
    }

    @Test
    void failedPeerRemovalAclPostLeavesPeerAndGroupMembershipForRetry() {
        Peer peer = removingPeer();
        PrivateChannel channel = channel("queue", PrivateChannelStatus.CREATED, peer);
        addMembers("owner", "peer");
        doThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR)).when(client).postQpidAcl(any());
        assertThatThrownBy(() -> router.syncPrivateChannels(owner, delta)).isInstanceOf(HttpServerErrorException.class);
        assertThat(channel.getPeers()).contains(peer);
        assertThat(delta.findByPrivateChannelUserName("peer")).isNotNull();
        verify(repository, never()).save(any());
    }

    @Test
    void removeLastPeerRevokesAllDuplicateReadRules() {
        PrivateChannel channel = channel("queue", PrivateChannelStatus.CREATED, removingPeer());
        addMembers("owner", "peer");
        acl.addQueueReadAccess("peer", "queue");
        acl.addQueueReadAccess("peer", "queue");
        router.syncPrivateChannels(owner, delta);
        assertThat(channel.getPeers()).isEmpty();
        assertThat(acl.containsRule(VirtualHostAccessController.createQueueReadAccessRule("peer", "queue"))).isFalse();
        assertThat(delta.findByPrivateChannelUserName("peer")).isNull();
        assertThat(delta.findByPrivateChannelUserName("owner")).isNotNull();
    }

    @Test
    void retryCreationDoesNotDuplicateAclRules() {
        channel("queue", PrivateChannelStatus.REQUESTED, new Peer("peer"));
        acl.addQueueReadAccess("owner", "queue");
        acl.addExchangeWriteAccess("owner", "queue");
        acl.addQueueReadAccess("peer", "queue");
        router.syncPrivateChannels(owner, delta);
        assertThat(acl.getRules()).filteredOn(rule -> rule.equals(
                VirtualHostAccessController.createQueueReadAccessRule("peer", "queue"))).hasSize(1);
        assertThat(acl.getRules()).hasSize(4);
    }

    @Test
    void removePeerKeepsMembershipNeededByRequestedChannel() {
        channel("queue", PrivateChannelStatus.CREATED, removingPeer());
        channels.add(new PrivateChannel(Set.of(new Peer("peer")), PrivateChannelStatus.REQUESTED,
                new PrivateChannelEndpoint("host", 5671, "other"), "other-owner"));
        addMembers("owner", "peer");
        router.syncPrivateChannels(owner, delta);
        assertThat(delta.findByPrivateChannelUserName("peer")).isNotNull();
        verify(client, never()).removePrivateChannelMemberFromGroup(new PrivateChannelMember("peer"));
    }

    @Test
    void removePeerKeepsMembershipWhenPeerOwnsRequestedChannel() {
        channel("queue", PrivateChannelStatus.CREATED, removingPeer());
        channels.add(new PrivateChannel(Set.of(), PrivateChannelStatus.REQUESTED,
                new PrivateChannelEndpoint("host", 5671, "other"), "peer"));
        addMembers("owner", "peer");
        router.syncPrivateChannels(owner, delta);
        assertThat(delta.findByPrivateChannelUserName("peer")).isNotNull();
    }

    @Test
    void peersMarkedForRemovalInOtherChannelsDoNotKeepMembership() {
        channel("queue", PrivateChannelStatus.CREATED, removingPeer());
        channels.add(new PrivateChannel(Set.of(removingPeer()), PrivateChannelStatus.CREATED,
                new PrivateChannelEndpoint("host", 5671, "other"), "other-owner"));
        addMembers("owner", "peer");
        router.syncPrivateChannels(owner, delta);
        assertThat(delta.findByPrivateChannelUserName("peer")).isNull();
    }

    @Test
    void tearDownMultipleChannelsRemovesSharedMembersOnce() {
        channel("first", PrivateChannelStatus.TEAR_DOWN, new Peer("peer"));
        channel("second", PrivateChannelStatus.TEAR_DOWN, new Peer("peer"));
        addMembers("owner", "peer");
        delta.addQueue(new Queue("first"));
        delta.addQueue(new Queue("second"));
        router.syncPrivateChannels(owner, delta);
        verify(client).removePrivateChannelMemberFromGroup(new PrivateChannelMember("owner"));
        verify(client).removePrivateChannelMemberFromGroup(new PrivateChannelMember("peer"));
        assertThat(delta.findByQueueName("first")).isNull();
        assertThat(delta.findByQueueName("second")).isNull();
        verify(repository, times(2)).delete(any());
    }

    @Test
    void tearDownRevokesOwnerAndPeerRulesBeforeRemovingQueueAndMembers() {
        channel("queue", PrivateChannelStatus.TEAR_DOWN, new Peer("peer"));
        addMembers("owner", "peer");
        delta.addQueue(new Queue("queue"));
        acl.addQueueReadAccess("owner", "queue");
        acl.addExchangeWriteAccess("owner", "queue");
        acl.addQueueReadAccess("peer", "queue");
        acl.addExchangeWriteAccess("owner", "queue");
        router.syncPrivateChannels(owner, delta);
        assertThat(acl.getRules()).hasSize(1);
        var order = inOrder(client);
        order.verify(client).postQpidAcl(any());
        order.verify(client).removeQueue(any());
        order.verify(client, times(2)).removePrivateChannelMemberFromGroup(any());
    }

    @Test
    void failedQueueRemovalDoesNotDeleteChannelAndCanBeRetried() {
        PrivateChannel channel = channel("queue", PrivateChannelStatus.TEAR_DOWN, new Peer("peer"));
        addMembers("owner", "peer");
        delta.addQueue(new Queue("queue"));
        doThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR)).doNothing().when(client).removeQueue(any());
        assertThatThrownBy(() -> router.syncPrivateChannels(owner, delta)).isInstanceOf(HttpServerErrorException.class);
        verify(repository, never()).delete(any());
        assertThat(delta.findByQueueName("queue")).isNotNull();
        router.syncPrivateChannels(owner, delta);
        verify(repository).delete(channel);
        assertThat(delta.findByQueueName("queue")).isNull();
    }

    @Test
    void addingAndRemovingPeersUsesOneAclUpdateAndOneSave() {
        Peer requestedPeer = new Peer("new-peer");
        Peer removedPeer = removingPeer();
        PrivateChannel channel = channel("queue", PrivateChannelStatus.CREATED, requestedPeer, removedPeer);
        addMembers("owner", "peer");
        acl.addQueueReadAccess("peer", "queue");

        router.syncPrivateChannels(owner, delta);

        assertThat(channel.getPeers()).containsExactly(requestedPeer);
        assertThat(requestedPeer.getStatus()).isEqualTo(PeerStatus.CREATED);
        assertThat(acl.containsRule(VirtualHostAccessController.createQueueReadAccessRule("new-peer", "queue"))).isTrue();
        assertThat(acl.containsRule(VirtualHostAccessController.createQueueReadAccessRule("peer", "queue"))).isFalse();
        verify(client).getQpidAcl();
        verify(client).postQpidAcl(any());
        verify(repository).save(channel);
    }

    @Test
    void tearingDownChannelDoesNotRemoveAndReaddOwnerNeededByRequestedChannel() {
        channel("old-queue", PrivateChannelStatus.TEAR_DOWN);
        channel("new-queue", PrivateChannelStatus.REQUESTED);
        addMembers("owner");

        router.syncPrivateChannels(owner, delta);

        assertThat(delta.findByPrivateChannelUserName("owner")).isNotNull();
        verify(client, never()).removePrivateChannelMemberFromGroup(new PrivateChannelMember("owner"));
        verify(client, never()).addPrivateChannelMemberToGroup("owner");
    }

    private PrivateChannel channel(String queue, PrivateChannelStatus status, Peer... peers) {
        PrivateChannel channel = new PrivateChannel(Set.of(peers), status,
                new PrivateChannelEndpoint("host", 5671, queue), owner.getName());
        channels.add(channel);
        return channel;
    }

    private Peer removingPeer() {
        Peer peer = new Peer("peer");
        peer.setStatus(PeerStatus.TEAR_DOWN);
        return peer;
    }

    private void addMembers(String... names) {
        for (String name : names) {
            delta.addPrivateChannelUser(new PrivateChannelMember(name));
        }
    }
}
