package engine.systems.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import engine.Game;
import engine.network.handler.INetworkHandler;
import engine.network.messages.c2s.InputMessage;
import engine.utils.Direction;
import engine.utils.Vector2;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class MovementInputSystemTest {

  private MovementInputSystem system;
  private INetworkHandler network;
  private MockedStatic<Game> gameMock;

  @BeforeEach
  void setUp() {
    system = new MovementInputSystem();
    network = mock(INetworkHandler.class);

    gameMock = mockStatic(Game.class);
    gameMock.when(Game::network).thenReturn(network);

    // Drain any input left by a previous test before verifying this test's messages.
    new MovementInputSystem().execute();
    clearInvocations(network);
  }

  @AfterEach
  void tearDown() {
    try {
      new MovementInputSystem().execute();
    } finally {
      gameMock.close();
    }
  }

  /**
   * Verifies that a movement message with the expected direction was sent.
   *
   * @param expectedDirection expected movement direction
   */
  private void verifyMovementInput(Vector2 expectedDirection) {
    ArgumentCaptor<InputMessage> captor = ArgumentCaptor.forClass(InputMessage.class);

    verify(network).sendInput(captor.capture());

    InputMessage actual = captor.getValue();

    assertEquals(InputMessage.Action.MOVE, actual.action());

    InputMessage.Move move = actual.payloadAs(InputMessage.Move.class);

    assertEquals(expectedDirection.x(), move.direction().x());
    assertEquals(expectedDirection.y(), move.direction().y());
  }

  /** Verifies that a zero-direction stop message was sent over both transports. */
  private void verifyStopMessage() {
    ArgumentCaptor<InputMessage> captor = ArgumentCaptor.forClass(InputMessage.class);

    verify(network).sendInput(captor.capture());

    InputMessage actual = captor.getValue();

    assertEquals(InputMessage.Action.MOVE, actual.action());

    InputMessage.Move move = actual.payloadAs(InputMessage.Move.class);

    assertTrue(move.direction().isZero());

    verify(network).send(eq((short) 0), eq(actual), eq(true));
  }

  @Test
  void executeShouldSendMovementInputWhenDirectionIsHeld() {
    MovementInputSystem.hold(Direction.UP);

    system.execute();

    verifyMovementInput(Vector2.of(0, 1));
  }

  @Test
  void executeShouldCombineMultipleHeldDirections() {
    MovementInputSystem.hold(Direction.RIGHT);
    MovementInputSystem.hold(Direction.UP);

    system.execute();

    verifyMovementInput(Vector2.of(1, 1));
  }

  @Test
  void oppositeHeldDirectionsShouldCancelOut() {
    MovementInputSystem.hold(Direction.LEFT);
    MovementInputSystem.hold(Direction.RIGHT);

    system.execute();

    verifyNoInteractions(network);
  }

  @Test
  void executeShouldNormalizeMultipleIdenticalDirections() {
    MovementInputSystem.hold(Direction.RIGHT);
    MovementInputSystem.hold(Direction.RIGHT);

    system.execute();

    verifyMovementInput(Vector2.of(1, 0));
  }

  @Test
  void executeShouldResetHeldInputAfterExecution() {
    MovementInputSystem.hold(Direction.UP);

    system.execute();
    system.execute();

    ArgumentCaptor<InputMessage> captor = ArgumentCaptor.forClass(InputMessage.class);

    verify(network, times(2)).sendInput(captor.capture());

    var messages = captor.getAllValues();

    // First execution sends movement.
    assertEquals(InputMessage.Action.MOVE, messages.getFirst().action());

    Vector2 movement = messages.getFirst().payloadAs(InputMessage.Move.class).direction();

    assertEquals(0f, movement.x());
    assertEquals(1f, movement.y());

    // Second execution sends stop.
    Vector2 stop = messages.get(1).payloadAs(InputMessage.Move.class).direction();

    assertTrue(stop.isZero());

    // Stop must also be sent reliably over TCP.
    verify(network).send(eq((short) 0), eq(messages.get(1)), eq(true));
  }

  @Test
  void executeShouldSendStopWhenMovementEnds() {
    MovementInputSystem.hold(Direction.UP);
    system.execute();

    clearInvocations(network);

    system.execute();

    verifyStopMessage();
  }

  @Test
  void executeShouldNotSendStopIfPlayerNeverMoved() {
    system.execute();

    verifyNoInteractions(network);
  }

  @Test
  void executeShouldNotSendRepeatedStopMessages() {
    MovementInputSystem.hold(Direction.UP);
    system.execute();

    clearInvocations(network);

    system.execute();
    system.execute();

    verifyStopMessage();
    verifyNoMoreInteractions(network);
  }

  @Test
  void executeShouldResumeMovementAfterStop() {
    MovementInputSystem.hold(Direction.UP);
    system.execute();

    system.execute();

    clearInvocations(network);

    MovementInputSystem.hold(Direction.RIGHT);
    system.execute();

    verifyMovementInput(Vector2.of(1, 0));
  }

  @Test
  void stopShouldKeepSystemRunning() {
    MovementInputSystem.hold(Direction.UP);

    system.stop();
    system.execute();

    verifyMovementInput(Vector2.of(0, 1));
  }
}
