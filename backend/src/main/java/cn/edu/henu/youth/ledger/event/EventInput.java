package cn.edu.henu.youth.ledger.event;

import java.time.LocalDate;

public record EventInput(
    String name,
    LocalDate eventDate,
    String location,
    String chief,
    String hostCamera,
    String sideCamera,
    String copywriter,
    String typesetter,
    String editor,
    String duty,
    String remark) {
}
