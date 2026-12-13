package com.vabanque.timesync;

import com.vabanque.engine.ClockProfile;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ClockSyncServiceTest {

    private final ClockSyncService service = new ClockSyncService();

    @Test
    void computesOffsetAndRttFromAcknowledgedPongs() {
        // Client clock is 1000 ms behind the server; one-way delay 10 ms, server processing 1 ms.
        for (int seq = 1; seq <= 6; seq++) {
            double t0 = seq * 100.0;                 // client send
            double t1 = t0 + 1000 + 10;              // server receive
            double t2 = t1 + 1;                      // server send
            double t3 = t2 - 1000 + 10;              // client receive
            service.recordPong("s", seq, t0, t1, t2);
            service.acknowledge("s", seq, t3);
        }

        ClockProfile profile = service.profile("s");
        assertThat(profile.ready()).isTrue();
        assertThat(profile.offsetMs()).isCloseTo(1000, within(1e-9));
        assertThat(profile.rttMs()).isCloseTo(20, within(1e-9));
        assertThat(profile.jitterMs()).isZero();
    }

    @Test
    void usesOffsetOfTheLowestRttSample() {
        service.recordPong("s", 1, 0, 60, 60);     // asymmetric slow sample: 60 ms there, 0 back
        service.acknowledge("s", 1, 60);
        service.recordPong("s", 2, 100, 105, 105); // fast symmetric sample
        service.acknowledge("s", 2, 110);

        ClockProfile profile = service.profile("s");
        assertThat(profile.offsetMs()).isZero();
        assertThat(profile.samples()).isEqualTo(2);
    }

    @Test
    void ignoresAcksForUnknownPongsAndImplausibleSamples() {
        service.acknowledge("s", 1, 50);
        assertThat(service.profile("s")).isEqualTo(ClockProfile.NONE);

        service.recordPong("s", 1, 0, 10, 10);
        service.acknowledge("s", 2, 20);          // wrong seq
        service.acknowledge("s", 1, 5000);        // RTT 5 s → dropped
        service.acknowledge("s", 1, 20);          // already consumed
        assertThat(service.profile("s").samples()).isZero();

        service.remove("s");
        assertThat(service.profile("s")).isEqualTo(ClockProfile.NONE);
    }
}
