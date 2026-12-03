package com.woorizip.reaction.api;

import java.util.List;

import com.woorizip.common.family.CurrentMember;
import com.woorizip.reaction.application.ReactionService;
import com.woorizip.reaction.application.ReactionService.ReactionGroup;
import com.woorizip.reaction.domain.ReactionType;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 답변에 반응 남기기와 취소 (docs/plans/answers.md "PR 3: 반응"). 가족 경로라 구성원 확인을 거친다(ADR 0008). 내
 * 답변에는 반응할 수 없다(403).
 */
@RestController
class ReactionController {

	private final ReactionService reactions;

	ReactionController(ReactionService reactions) {
		this.reactions = reactions;
	}

	/** 반응을 남긴다. 이미 남겼으면 그대로 두고, 그 답변의 반응을 돌려준다. */
	@PutMapping("/families/{familyId}/answers/{answerId}/reactions/{type}")
	List<ReactionGroup> addReaction(@PathVariable long familyId, @PathVariable long answerId,
			@PathVariable ReactionType type, @Parameter(hidden = true) CurrentMember member) {
		return this.reactions.add(member, answerId, type);
	}

	/** 반응을 취소한다. 남긴 적이 없어도 성공이고, 그 답변의 반응을 돌려준다. */
	@DeleteMapping("/families/{familyId}/answers/{answerId}/reactions/{type}")
	List<ReactionGroup> removeReaction(@PathVariable long familyId, @PathVariable long answerId,
			@PathVariable ReactionType type, @Parameter(hidden = true) CurrentMember member) {
		return this.reactions.remove(member, answerId, type);
	}

}
