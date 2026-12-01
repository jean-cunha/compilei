package com.example.linha.linux;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ServiceStateTest {

    @Test
    public void startIsRequestedOnlyOnceWhileRunning() {
        ServiceState s = new ServiceState();
        assertFalse(s.needsStart()); // nenhum processo

        Object a = new Object();
        s.add(a);
        assertTrue(s.needsStart());
        Object b = new Object();
        s.add(b);
        assertFalse(s.needsStart()); // já pedido: não pede de novo
        assertEquals(2, s.count());
    }

    @Test
    public void shortCommandEndingBeforeServiceRunsIsNotStoppedFromOutside() {
        ServiceState s = new ServiceState();
        Object a = new Object();
        s.add(a);
        assertTrue(s.needsStart());
        s.remove(a); // comando curto terminou antes do onStartCommand
        // Continua "pedido": quem para é o serviço, depois do startForeground.
        assertTrue(s.isStarted());
        assertFalse(s.needsStart());
        assertEquals(0, s.checkIn()); // o serviço vê 0 e vai parar
        assertFalse(s.isStarted());
    }

    @Test
    public void processStartingAfterServiceDecidedToStopRequestsAgain() {
        ServiceState s = new ServiceState();
        Object a = new Object();
        s.add(a);
        assertTrue(s.needsStart());
        s.remove(a);
        assertEquals(0, s.checkIn());

        Object b = new Object();
        s.add(b);
        assertTrue(s.needsStart()); // novo pedido, com startId maior
        assertEquals(1, s.checkIn()); // o serviço vê o processo e não para
        assertTrue(s.isStarted());
    }

    @Test
    public void checkInWithProcessesKeepsServiceRequested() {
        ServiceState s = new ServiceState();
        Object a = new Object();
        s.add(a);
        assertTrue(s.needsStart());
        assertEquals(1, s.checkIn());
        assertTrue(s.isStarted());
        assertFalse(s.needsStart());
    }

    @Test
    public void failedStartIsRetriedByNextProcess() {
        ServiceState s = new ServiceState();
        Object a = new Object();
        s.add(a);
        assertTrue(s.needsStart());
        s.startFailed();
        s.add(new Object());
        assertTrue(s.needsStart());
    }

    @Test
    public void unexpectedStopAllowsNewRequest() {
        ServiceState s = new ServiceState();
        s.add(new Object());
        assertTrue(s.needsStart());
        s.stopped();
        assertTrue(s.needsStart());
    }

    @Test
    public void attachIgnoresEndedTokenAndShortCommands() {
        ServiceState s = new ServiceState();
        Object a = new Object();
        s.add(a);
        s.remove(a);
        s.attach(a, null);
        assertEquals(0, s.count()); // marcador já terminado não volta
        s.add(new Object()); // comando curto, sem processo interativo
        assertTrue(s.attached().isEmpty());
    }

    @Test
    public void attachAcceptsAnyStoppable() {
        ServiceState s = new ServiceState();
        Object a = new Object();
        s.add(a);
        Stoppable stop = () -> { };
        s.attach(a, stop);
        assertEquals(1, s.attached().size());
        assertTrue(s.attached().get(0) == stop);
    }
}
