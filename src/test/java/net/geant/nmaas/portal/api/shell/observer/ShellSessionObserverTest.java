package net.geant.nmaas.portal.api.shell.observer;

import net.geant.nmaas.api.dto.K8sShellCommandRequest;
import net.geant.nmaas.kubernetes.shell.observable.EchoShellSessionObservable;
import net.geant.nmaas.kubernetes.shell.observable.GenericShellSessionObservable;
import net.geant.nmaas.kubernetes.shell.observer.ShellSessionObserver;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

class ShellSessionObserverTest {

    /**
     * extend object under test to provide custom parameters
     */
    private static class TestableShellSessionObserver extends ShellSessionObserver {

        public TestableShellSessionObserver(SseEmitter emitter) {
            this.emitter = emitter;
            this.startExecutor();
        }
    }

    @Disabled("Requires a live shell session observable; the timeout-based emitter verification is flaky in CI")
    @Test
    void testObserver() throws IOException {
        GenericShellSessionObservable observable = new EchoShellSessionObservable("someId");
        SseEmitter mockEmitter = mock(SseEmitter.class);
        ShellSessionObserver observer = new TestableShellSessionObserver(mockEmitter);

        observable.addObserver(observer);

        observable.executeCommand(new K8sShellCommandRequest("some command", ""));

        // one heartbeat and one message
//
        ArgumentCaptor<SseEmitter.SseEventBuilder> captor = ArgumentCaptor.forClass(SseEmitter.SseEventBuilder.class);
        verify(mockEmitter, timeout(300).times(2)).send(captor.capture());

        observer.complete();
        observable.complete();
    }

}
