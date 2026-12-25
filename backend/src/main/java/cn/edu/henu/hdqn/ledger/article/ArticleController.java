package cn.edu.henu.hdqn.ledger.article;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.ClientIp;
import cn.edu.henu.hdqn.security.RequireSystem;
import cn.edu.henu.hdqn.security.SystemRegistry;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ledger/articles")
@RequireSystem(SystemRegistry.LEDGER)
public class ArticleController {

  public record BulkDeleteInput(List<Long> ids) {
  }

  public record ImportInput(List<ArticleService.ImportRow> rows) {
  }

  private final ArticleService articles;

  public ArticleController(ArticleService articles) {
    this.articles = articles;
  }

  @GetMapping
  public ApiResponse<ArticleDtos.ArticleListView> list(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String month,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String person,
      @RequestParam(defaultValue = "false") boolean mine,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    return ApiResponse.ok(articles.list(status, month, keyword, person, mine, user));
  }

  @PostMapping
  public ApiResponse<ArticleDtos.ArticleSaveResult> create(
      @RequestBody ArticleService.ArticleInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(articles.create(input, user, ClientIp.of(request)));
  }

  @PutMapping("/{id}")
  public ApiResponse<ArticleDtos.ArticleSaveResult> update(
      @PathVariable long id,
      @RequestBody ArticleService.ArticleInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(articles.update(id, input, user, ClientIp.of(request)));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    articles.delete(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PostMapping("/bulk-delete")
  public ApiResponse<ArticleDtos.BulkDeleteResult> bulkDelete(
      @RequestBody BulkDeleteInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    int deleted = articles.bulkDelete(input == null ? List.of() : input.ids(), user, ClientIp.of(request));
    return ApiResponse.ok(new ArticleDtos.BulkDeleteResult(deleted));
  }

  @PostMapping("/import")
  public ApiResponse<ArticleDtos.ImportResult> importRows(
      @RequestBody ImportInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(articles.importRows(input == null ? List.of() : input.rows(), user, ClientIp.of(request)));
  }
}
