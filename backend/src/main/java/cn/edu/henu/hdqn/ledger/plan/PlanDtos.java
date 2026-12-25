package cn.edu.henu.hdqn.ledger.plan;

import java.util.List;

public final class PlanDtos {

  private PlanDtos() {
  }

  public record PlanSummary(long total, long done, long pending, long overdue) {
  }

  public record PlanListView(List<PlanView> items, PlanSummary summary, String month) {
  }

  public record ImportResult(int inserted, int skipped, List<String> errors) {
  }

  public record BulkDeleteResult(int deleted) {
  }
}
