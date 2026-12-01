package com.splitgraph.controller.v2;

import com.splitgraph.dto.v2.GroupDtosV2.AddMemberV2Request;
import com.splitgraph.dto.v2.GroupDtosV2.CreateGroupV2Request;
import com.splitgraph.dto.v2.GroupDtosV2.GroupDetailV2Response;
import com.splitgraph.dto.v2.GroupDtosV2.UpdateMemberRoleRequest;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.service.GroupServiceV2;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v2/groups")
@SecurityRequirement(name = "bearerAuth")
public class GroupV2Controller {

    private final GroupServiceV2 groupServiceV2;

    public GroupV2Controller(GroupServiceV2 groupServiceV2) {
        this.groupServiceV2 = groupServiceV2;
    }

    @PostMapping
    public ResponseEntity<GroupDetailV2Response> createGroup(@Valid @RequestBody CreateGroupV2Request request,
                                                             @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(groupServiceV2.createGroup(request, principal));
    }

    @GetMapping
    public ResponseEntity<List<GroupDetailV2Response>> listGroups(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(groupServiceV2.listMyGroups(principal));
    }

    @GetMapping("/{id}")
    public ResponseEntity<GroupDetailV2Response> getGroup(@PathVariable Long id,
                                                          @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(groupServiceV2.getGroupDetail(id, principal));
    }

    @PostMapping("/{id}/members")
    public ResponseEntity<GroupDetailV2Response> addMember(@PathVariable Long id,
                                                           @Valid @RequestBody AddMemberV2Request request,
                                                           @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(groupServiceV2.addMember(id, request, principal));
    }

    @PatchMapping("/{id}/members/{userId}/role")
    public ResponseEntity<GroupDetailV2Response> updateRole(@PathVariable Long id,
                                                            @PathVariable Long userId,
                                                            @Valid @RequestBody UpdateMemberRoleRequest request,
                                                            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(groupServiceV2.updateMemberRole(id, userId, request, principal));
    }
}
