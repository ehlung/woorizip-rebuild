package com.woorizip.reaction.domain;

/**
 * 반응 종류 (docs/plans/answers.md 2026-12-02, 2026-12-03). 화면 문구가 바뀌어도 그대로 쓸 수 있게 그림의 뜻으로
 * 이름을 지었다. 앱은 이 순서대로 보여 준다.
 */
public enum ReactionType {

	/** ❤️ 좋아요 */
	LOVE,

	/** 😂 웃겨요 */
	LAUGH,

	/** 🥹 뭉클해요 */
	TOUCHED,

	/** 👏 대단해요 */
	CLAP

}
