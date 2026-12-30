const test = require('node:test');
const assert = require('node:assert/strict');
const {strip,elongated,remaining}=require('../speech-text');

test('stop commands only match the end of a whole phrase',()=>{
  assert.equal(strip('پیام، تموم!','تمام'),'پیام');
  assert.equal(strip('ناتمام','تمام'),'ناتمام');
  assert.equal(strip('تمام شد','تمام'),'تمام شد');
  assert.equal(strip('تست، کافي‌است.','کافی است'),'تست');
  assert.equal(strip('hello STOP NOW!','stop now'),'hello');
  assert.equal(strip('تمام',''),'تمام');
});
test('stretched words and laughter follow Android rules',()=>{
  assert.equal(elongated('سلاااام سلامامام helloooo ههههههه'), 'سلام سلام hello هههههه');
  assert.equal(elongated('سی ی ی ی'), 'سی');
  assert.equal(elongated('book hello'), 'book hello');
});
test('voice confirmation waits for a pause but bounds background noise',()=>{
  assert.equal(remaining(350,600),500);
  assert.equal(remaining(850,50),470);
  assert.equal(remaining(850,520),0);
  assert.equal(remaining(2400,0),0);
});
