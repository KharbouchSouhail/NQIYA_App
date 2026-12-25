package ma.nqiya.org;

import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import ma.nqiya.org.OrganizationService.CreateOrgRequest;
import ma.nqiya.org.OrganizationService.InviteRequest;
import ma.nqiya.org.OrganizationService.MissionDto;
import ma.nqiya.org.OrganizationService.MissionRequest;
import ma.nqiya.org.OrganizationService.OrgDetail;
import ma.nqiya.org.OrganizationService.OrgSummary;
import ma.nqiya.org.OrganizationService.RoleChangeRequest;
import ma.nqiya.org.OrganizationService.RseReport;
import ma.nqiya.security.CurrentUser;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Organisations, cohorts and sponsored missions. No payment happens here. */
@RestController
@RequestMapping("/api/orgs")
public class OrganizationController {

    private final OrganizationService organizations;
    private final RsePdfService pdf;
    private final CurrentUser currentUser;

    public OrganizationController(OrganizationService organizations, RsePdfService pdf, CurrentUser currentUser) {
        this.organizations = organizations;
        this.pdf = pdf;
        this.currentUser = currentUser;
    }

    @GetMapping
    public List<OrgSummary> list() {
        return organizations.list();
    }

    @PostMapping
    public OrgDetail create(@Valid @RequestBody CreateOrgRequest request) {
        return organizations.create(currentUser.id(), request);
    }

    @GetMapping("/{id}")
    public OrgDetail detail(@PathVariable Long id) {
        return organizations.detail(id, currentUser.idIfPresent().orElse(null));
    }

    @PostMapping("/{id}/members")
    public OrgDetail invite(@PathVariable Long id, @Valid @RequestBody InviteRequest request) {
        return organizations.invite(id, currentUser.id(), request);
    }

    @PutMapping("/{id}/members/{userId}")
    public OrgDetail changeRole(@PathVariable Long id, @PathVariable Long userId,
                                @RequestBody RoleChangeRequest request) {
        return organizations.changeRole(id, currentUser.id(), userId, request.role());
    }

    @DeleteMapping("/{id}/members/{userId}")
    public ResponseEntity<Void> remove(@PathVariable Long id, @PathVariable Long userId) {
        organizations.removeMember(id, currentUser.id(), userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/missions")
    public List<MissionDto> missions(@PathVariable Long id) {
        return organizations.missions(id);
    }

    @PostMapping("/{id}/missions")
    public OrgDetail addMission(@PathVariable Long id, @Valid @RequestBody MissionRequest request) {
        return organizations.addMission(id, currentUser.id(), request);
    }

    @GetMapping("/{id}/impact")
    public RseReport impact(@PathVariable Long id,
                            @RequestParam(required = false) Instant from,
                            @RequestParam(required = false) Instant to) {
        return organizations.report(id, currentUser.id(), from, to);
    }

    /** PDF RSE en francais (les polices PDF standard ne rendent pas l'arabe). */
    @GetMapping("/{id}/impact.pdf")
    public ResponseEntity<byte[]> impactPdf(@PathVariable Long id,
                                            @RequestParam(required = false) Instant from,
                                            @RequestParam(required = false) Instant to) {
        RseReport report = organizations.report(id, currentUser.id(), from, to);
        byte[] body = pdf.render(report);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"impact-rse-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(body);
    }
}
