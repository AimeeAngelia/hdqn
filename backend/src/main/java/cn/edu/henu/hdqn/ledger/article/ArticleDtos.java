package cn.edu.henu.hdqn.ledger.article;

import java.time.LocalDate;
import java.util.List;

public final class ArticleDtos {

  private ArticleDtos() {
  }

  public record ArticleSummary(long published, long laidOut, long draft) {
  }

  public record ArticleListView(List<ArticleView> items, ArticleSummary summary) {
  }

  public record LinkedPlan(long id, String title, LocalDate plannedDate) {
  }

  public record ArticleSaveResult(ArticleView item, LinkedPlan linkedPlan) {
  }

  public record ImportResult(int inserted, int skipped, int linked, List<String> errors) {
  }

  public record BulkDeleteResult(int deleted) {
  }
}
