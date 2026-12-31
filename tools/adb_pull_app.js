// Pull a file from the debug app's private storage without PowerShell text mangling.
// Uses a file descriptor for stdout (no pipes, keeps binary intact).
// Usage: node adb_pull_app.js <serial> <remote-relative-path> <local-path>
const { spawnSync } = require('child_process');
const fs = require('fs');
const path = require('path');
const [serial, remote, local] = process.argv.slice(2);
if (!serial || !remote || !local) {
  console.error('usage: node adb_pull_app.js <serial> <remote> <local>');
  process.exit(2);
}
function findAdb() {
  if (process.env.ADB) return process.env.ADB;
  const sdk = process.env.ANDROID_HOME || process.env.ANDROID_SDK_ROOT;
  if (sdk) return path.join(sdk, 'platform-tools', process.platform === 'win32' ? 'adb.exe' : 'adb');
  return 'adb';
}
const pkg = process.env.TAPFORME_APPLICATION_ID || 'com.momhelper';
fs.mkdirSync(path.dirname(local), { recursive: true });
const fd = fs.openSync(local, 'w');
const r = spawnSync(findAdb(), ['-s', serial, 'exec-out', 'run-as', pkg, 'cat', remote], {
  stdio: ['ignore', fd, 'inherit'],
});
fs.closeSync(fd);
if (r.error) console.error('spawn error: ' + r.error.message);
if (r.status !== 0) {
  console.error('adb failed: status=' + r.status + ' signal=' + r.signal);
  process.exit(1);
}
console.log('pulled ' + fs.statSync(local).size + ' bytes -> ' + local);
