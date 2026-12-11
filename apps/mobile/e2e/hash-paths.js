// 주어진 파일과 폴더(안의 파일 전부)의 경로와 내용을 정해진 순서로 읽어 SHA-256 해시를 출력한다.
// E2E 빌드가 네이티브 빌드를 다시 써도 되는지 가릴 때 쓴다(native-key.sh, build.sh).
// 쓰는 법: node e2e/hash-paths.js <경로>...   없는 경로는 이름만 해시에 넣는다. `-`는 표준 입력의 내용이다.
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');

const hash = crypto.createHash('sha256');

function add(target) {
  hash.update(`${target}\n`);
  if (target === '-') {
    hash.update(fs.readFileSync(0));
    return;
  }
  if (!fs.existsSync(target)) {
    hash.update('(없음)\n');
    return;
  }
  if (fs.statSync(target).isDirectory()) {
    for (const name of fs.readdirSync(target).sort()) {
      add(path.join(target, name));
    }
    return;
  }
  hash.update(fs.readFileSync(target));
}

for (const target of process.argv.slice(2)) {
  add(target);
}
console.log(hash.digest('hex'));
