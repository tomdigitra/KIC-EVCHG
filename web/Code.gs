/**
 * EV 충전기록 웹앱 (Google Apps Script)
 *
 * 화면(index.html)은 사진 촬영, 충전량 인식, 차량 선택을 하고
 * 이 파일(서버 쪽)이 사진을 ImgBB에 올린 뒤 잔디 "전기차 충전 기록" 토픽으로 보낸다.
 * 웹훅 주소와 ImgBB 키는 여기에만 있고 사용자 브라우저에는 보이지 않는다.
 */
const CONFIG = {
  // 잔디 "전기차 충전 기록" 토픽의 Incoming Webhook
  WEBHOOK: 'https://wh.jandi.com/connect-api/webhook/14156049/512b0667bb8fc7f4206fa8c27c4ca093',
  // 사진 업로드용 ImgBB API 키 (api.imgbb.com 에서 무료 발급)
  IMGBB_KEY: '077e531f784c9bac9b7466caa99e7351',
  // 차량 이름 (차가 바뀌면 여기만 고치고 [배포 > 배포 관리 > 수정 > 새 버전])
  CARS: ['GV70', 'PV5'],
  APP_TITLE: 'EV 충전기록',
};

function doGet() {
  const t = HtmlService.createTemplateFromFile('index');
  t.config = JSON.stringify({ cars: CONFIG.CARS, title: CONFIG.APP_TITLE });
  return t.evaluate()
    .setTitle(CONFIG.APP_TITLE)
    .addMetaTag('viewport', 'width=device-width, initial-scale=1');
}

/**
 * GitHub Pages 화면(docs/index.html)에서 부르는 입구.
 * 화면은 {fn, args}를 text/plain으로 보내고, 결과를 {ok, result} 또는 {ok:false, error}로 받는다.
 */
function doPost(e) {
  let out;
  try {
    const req = JSON.parse(e.postData.contents);
    const fns = { uploadImage: uploadImage, postRecord: postRecord, postTest: postTest };
    const f = fns[req.fn];
    if (!f) throw new Error('알 수 없는 요청입니다.');
    out = { ok: true, result: f.apply(null, req.args || []) };
  } catch (err) {
    out = { ok: false, error: err && err.message ? err.message : String(err) };
  }
  return ContentService.createTextOutput(JSON.stringify(out)).setMimeType(ContentService.MimeType.JSON);
}

/** 사진(JPEG base64)을 ImgBB에 올리고 이미지 주소를 돌려준다. */
function uploadImage(base64, name) {
  if (!base64 || base64.length > 8 * 1024 * 1024) throw new Error('사진이 없거나 너무 큽니다.');
  const res = UrlFetchApp.fetch('https://api.imgbb.com/1/upload?key=' + encodeURIComponent(CONFIG.IMGBB_KEY), {
    method: 'post',
    payload: { image: base64, name: String(name || 'ev').slice(0, 60) },
    muteHttpExceptions: true,
  });
  const code = res.getResponseCode();
  const body = res.getContentText();
  if (code < 200 || code > 299) throw new Error('사진 업로드 실패 (' + code + '): ' + body.slice(0, 150));
  const data = JSON.parse(body).data;
  return data.url || data.display_url;
}

/** 잔디 토픽에 충전 기록을 올린다. */
function postRecord(r) {
  const car = String(r.car || '');
  const kwh = Number(String(r.kwh || '').replace(',', '.'));
  const reporter = String(r.reporter || '').trim().slice(0, 20);
  const memo = String(r.memo || '').trim().slice(0, 200);
  const whenText = String(r.whenText || '').slice(0, 40);
  const imageUrl = /^https:\/\/i\.ibb\.co\//.test(r.imageUrl || '') ? r.imageUrl : null;
  if (CONFIG.CARS.indexOf(car) < 0) throw new Error('차량을 골라 주세요.');
  if (!(kwh > 0 && kwh <= 300)) throw new Error('충전량을 확인해 주세요.');
  if (!reporter) throw new Error('이름을 입력해 주세요.');
  const k = kwh.toFixed(2);

  const info = [
    { title: '차량', description: car },
    { title: '충전량', description: k + ' kWh' },
    { title: '충전 일시', description: whenText },
    { title: '기록자', description: reporter },
  ];
  if (memo) info.push({ title: '메모', description: memo });
  if (imageUrl) info.push({ title: '충전 완료 사진', description: '[원본 보기](' + imageUrl + ')', imageUrl: imageUrl });

  send_({
    body: '[전기차 충전] ' + car + ' · ' + k + ' kWh · ' + reporter,
    connectColor: '#1E8E3E',
    connectInfo: info,
  });
  return true;
}

/** 설정 화면의 '시험 메시지'. */
function postTest(reporter) {
  send_({ body: '[전기차 충전] 웹앱 연결 시험 메시지입니다. (' + String(reporter || '').slice(0, 20) + ')' });
  return true;
}

function send_(json) {
  const res = UrlFetchApp.fetch(CONFIG.WEBHOOK, {
    method: 'post',
    contentType: 'application/json',
    headers: { Accept: 'application/vnd.tosslab.jandi-v2+json' },
    payload: JSON.stringify(json),
    muteHttpExceptions: true,
  });
  const code = res.getResponseCode();
  if (code < 200 || code > 299) throw new Error('잔디 전송 실패 (' + code + '): ' + res.getContentText().slice(0, 150));
}
