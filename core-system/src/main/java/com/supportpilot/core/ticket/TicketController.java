package com.supportpilot.core.ticket;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TicketController {

  private final TicketService ticketService;

  public TicketController(TicketService ticketService) {
    this.ticketService = ticketService;
  }

  @PostMapping("/api/v1/tickets")
  public ResponseEntity<TicketResponse> create(@Valid @RequestBody CreateTicketRequest request) {
    return respond(ticketService.createTicket(request));
  }

  @PostMapping("/api/v1/disputes")
  public ResponseEntity<TicketResponse> dispute(@Valid @RequestBody DisputeRequest request) {
    return respond(ticketService.dispute(request));
  }

  @GetMapping("/api/v1/tickets/{id}")
  public TicketResponse get(@PathVariable String id) {
    return ticketService.get(id);
  }

  @GetMapping("/api/v1/customers/{customerId}/tickets")
  public List<TicketResponse> list(@PathVariable String customerId) {
    return ticketService.list(customerId);
  }

  private ResponseEntity<TicketResponse> respond(TicketWrite write) {
    HttpStatus status = write.created() ? HttpStatus.CREATED : HttpStatus.OK;
    return ResponseEntity.status(status).body(write.ticket());
  }
}
