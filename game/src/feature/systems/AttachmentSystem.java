package feature.systems;

import engine.Entity;
import engine.System;
import engine.components.PositionComponent;
import engine.systems.PositionSync;
import engine.utils.components.MissingComponentException;
import feature.components.AttachmentComponent;

/**
 * This system takes 2 PositionComponents and attaches them in a way where one PositionComponent
 * copies the position of another one.
 *
 * <p>The copied component will be ether at a fixed point which is the {@link AttachmentComponent}
 * offset or if the offset is Vector2.ZERO it will be infront of the origin component. The distance
 * between these two can be scaled with the scale of the {@link AttachmentComponent}.
 */
public class AttachmentSystem extends System {

  /** Creates a new AttachmentSystem. */
  public AttachmentSystem() {
    super(AttachmentComponent.class);
  }

  /** Updates the position of all attached PositionComponents. */
  @Override
  public void execute() {
    filteredEntityStream().map(this::buildDataObject).forEach(this::applyAttachment);
  }

  /**
   * Builds a data object for better handling in the system.
   *
   * @param e The entity that has the {@link AttachmentComponent}.
   * @return A {@link ASData} object with all relevant data.
   */
  private ASData buildDataObject(Entity e) {
    PositionComponent copypc =
        e.fetch(PositionComponent.class)
            .orElseThrow(() -> MissingComponentException.build(e, PositionComponent.class));

    AttachmentComponent ac =
        e.fetch(AttachmentComponent.class)
            .orElseThrow(() -> MissingComponentException.build(e, AttachmentComponent.class));

    return new ASData(e, ac, copypc, ac.getOrigin());
  }

  /**
   * Applies the attachment logic.
   *
   * <p>if isRotatingWithOrigin from the {@link AttachmentComponent} is true the position of the
   * copied PositionComponent gets set in front of the one origin with a distance of one tile. This
   * can be scaled with the scale of the {@link AttachmentComponent}.
   *
   * <p>if isRotatingWithOrigin from the {@link AttachmentComponent} is false the position of the
   * copied PositionComponent gets set on the origin with an offset. The distance of this can be
   * scaled with the scale of the {@link AttachmentComponent}.
   *
   * @param asData The Attachment Data with the attached Components.
   */
  private void applyAttachment(ASData asData) {
    if (asData.ac.isRotatingWithOrigin()) {
      asData.copypc.position(
          asData
              .originpc
              .position()
              .translate(asData.originpc.viewDirection().scale(asData.ac.getScale())));
      if (asData.ac.isTextureRotating()) {
        switch (asData.originpc.viewDirection()) {
          case UP -> {
            asData.copypc.rotation(90);
          }
          case RIGHT -> {
            asData.copypc.rotation(0);
          }
          case DOWN -> {
            asData.copypc.rotation(270);
          }
          case LEFT -> {
            asData.copypc.rotation(180);
          }
          default -> {}
        }
      }

    } else {
      asData.copypc.position(
          asData.originpc.position().translate(asData.ac.getOffset().scale(asData.ac.getScale())));
    }
    PositionSync.syncPosition(asData.e);
  }

  private record ASData(
      Entity e, AttachmentComponent ac, PositionComponent copypc, PositionComponent originpc) {}
}
