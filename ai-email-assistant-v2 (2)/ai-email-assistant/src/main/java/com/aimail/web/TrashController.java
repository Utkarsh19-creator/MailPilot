package com.aimail.web;

import com.aimail.model.AccountEntity;
import com.aimail.trash.TrashService;
import com.aimail.web.Dtos.EmailDto;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Trash is user-controlled: nothing leaves it unless one of these endpoints is called with confirm=true. */
@RestController
@RequestMapping("/api/trash")
public class TrashController {
    private final CurrentAccount current;
    private final TrashService trash;

    public TrashController(CurrentAccount current, TrashService trash) {
        this.current = current;
        this.trash = trash;
    }

    @GetMapping
    public List<EmailDto> list(HttpSession s) {
        AccountEntity acc = current.require(s);
        return trash.list(acc.id).stream().map(EmailDto::of).toList();
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<Void> restore(HttpSession s, @PathVariable Long id) {
        trash.restore(current.require(s), id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(HttpSession s, @PathVariable Long id,
                                       @RequestParam(defaultValue = "false") boolean confirm) {
        trash.deletePermanently(current.require(s), id, confirm);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public Map<String, Integer> empty(HttpSession s, @RequestParam(defaultValue = "false") boolean confirm) {
        return Map.of("deleted", trash.emptyTrash(current.require(s), confirm));
    }
}
