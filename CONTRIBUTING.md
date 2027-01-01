# 일하는 규칙

커밋과 PR의 제목, 이름, 모양은 [조직의 기여 안내](https://github.com/Dev-Forge-Regime/.github/blob/main/CONTRIBUTING.md)를 따른다. 코드 주석과 새 문서는 영어로, 화면 문구는 한국어로 쓴다.

- 브랜치는 `origin/dev`에서 가르고 PR의 base는 `dev`다. PR은 하나의 일만 담는다. rebase와 force push 대신 merge로 맞춘다.
- 커밋 작성자와 Co-authored-by에는 사람만 적는다. `commit-attribution.yml`이 본다.
- CI가 실패하면 원인을 고친다. 검사를 끄거나, 단정을 지우거나, 커버리지 기준(줄 45%·분기 30%)을 낮추지 않는다.
- 시험은 버리는 컨테이너의 DB와 가짜 자료만 쓴다. FlowMat의 개발·운영 DB에 붙지 않는다. `.env`는 커밋하지 않는다.
- 이미 적용된 마이그레이션 파일은 고치지 않고 새 번호를 더한다.
- FlowMat과 나누는 HTTP 계약(경로·요청·응답·오류 봉투)의 뜻을 바꾸지 않는다. 더하는 것은 된다.
- 결정은 `docs/adr`에 번호를 붙여 적는다.
