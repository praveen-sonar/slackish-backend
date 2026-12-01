package com.slackish.channel;

import com.slackish.common.CurrentUserResolver;
import com.slackish.user.UserRepository;
import com.slackish.workspace.Membership;
import com.slackish.workspace.MembershipRepository;
import com.slackish.workspace.Workspace;
import com.slackish.workspace.WorkspaceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChannelJoinAccessControlTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired WorkspaceRepository workspaces;
    @Autowired ChannelRepository channels;
    @Autowired ChannelMemberRepository channelMembers;
    @Autowired MembershipRepository memberships;

    @Test
    void rejectsCrossWorkspaceJoinWithoutCreatingGrant() throws Exception {
        Long leadership = channel("acme", "leadership");
        Long bob = userId("bob@globex.io");

        join(leadership, "bob@globex.io").andExpect(status().isForbidden());

        assertThat(channelMembers.existsByChannelIdAndUserId(leadership, bob)).isFalse();
    }

    @Test
    void rejectsUnadmittedWorkspaceMemberFromPrivateChannelWithoutCreatingGrant() throws Exception {
        Long leadership = channel("acme", "leadership");
        Long amy = userId("amy@acme.io");

        join(leadership, "amy@acme.io").andExpect(status().isForbidden());

        assertThat(channelMembers.existsByChannelIdAndUserId(leadership, amy)).isFalse();
    }

    @Test
    void allowsExistingActivePrivateMemberToJoinIdempotently() throws Exception {
        Long leadership = channel("acme", "leadership");
        Long adam = userId("adam@acme.io");
        long grantsBefore = grantCount(leadership, adam);

        join(leadership, "adam@acme.io").andExpect(status().isOk());

        assertThat(grantCount(leadership, adam)).isEqualTo(grantsBefore).isEqualTo(1);
    }

    @Test
    void allowsActiveWorkspaceMemberToSelfJoinPublicChannel() throws Exception {
        Long general = channel("acme", "general");
        Long amy = userId("amy@acme.io");
        channelMembers.findByChannelIdAndUserId(general, amy).ifPresent(channelMembers::delete);
        assertThat(channelMembers.existsByChannelIdAndUserId(general, amy)).isFalse();

        join(general, "amy@acme.io").andExpect(status().isOk());

        assertThat(channelMembers.existsByChannelIdAndUserId(general, amy)).isTrue();
    }

    @Test
    void rejectsInactiveWorkspaceMemberEvenWhenAlreadyAdmittedToPrivateChannel() throws Exception {
        Long leadership = channel("acme", "leadership");
        Long adam = userId("adam@acme.io");
        Membership membership = memberships.findByWorkspaceIdAndUserId(workspace("acme"), adam).orElseThrow();
        membership.setActive(false);
        memberships.save(membership);

        join(leadership, "adam@acme.io").andExpect(status().isForbidden());

        assertThat(channelMembers.existsByChannelIdAndUserId(leadership, adam)).isTrue();
    }

    private org.springframework.test.web.servlet.ResultActions join(Long channelId, String email) throws Exception {
        return mvc.perform(post("/api/channels/{channelId}/join", channelId).session(session(email)));
    }

    private long grantCount(Long channelId, Long userId) {
        return channelMembers.findByChannelId(channelId).stream()
                .filter(member -> member.getUserId().equals(userId))
                .count();
    }

    private MockHttpSession session(String email) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(CurrentUserResolver.SESSION_UID, userId(email));
        return session;
    }

    private Long userId(String email) {
        return users.findByEmail(email).orElseThrow().getId();
    }

    private Long workspace(String slug) {
        return workspaces.findAll().stream()
                .filter(workspace -> workspace.getSlug().equals(slug))
                .map(Workspace::getId)
                .findFirst()
                .orElseThrow();
    }

    private Long channel(String workspaceSlug, String name) {
        return channels.findByWorkspaceId(workspace(workspaceSlug)).stream()
                .filter(channel -> channel.getName().equals(name))
                .map(Channel::getId)
                .findFirst()
                .orElseThrow();
    }
}
