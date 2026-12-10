import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {spawnSync} from 'node:child_process';
import {createHash} from 'node:crypto';

const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const [input,output]=process.argv.slice(2).map(p=>path.resolve(p));
if(!input||!output||input===output)throw new Error('Provide separate unsigned input and signed output APK paths.');
if(!process.env.JAVA_HOME||!process.env.ANDROID_HOME)throw new Error('Set JAVA_HOME and ANDROID_HOME.');
const signing=path.resolve(process.env.VOKIO_SIGNING_DIR || (()=>{throw Error('Set VOKIO_SIGNING_DIR to the public signing directory');})());
const env={...process.env,VOKIO_SIGNING_PASSWORD:fs.readFileSync(path.join(signing,'password.txt'),'utf8').trim()};
const java=path.join(process.env.JAVA_HOME,'bin',process.platform==='win32'?'java.exe':'java');
const signer=path.join(process.env.ANDROID_HOME,'build-tools/35.0.0/lib/apksigner.jar');
const run=args=>{
  const result=spawnSync(java,['-jar',signer,...args],{env,windowsHide:true,encoding:'utf8'});
  if(result.status!==0)throw new Error((result.stdout||'')+(result.stderr||'')+(result.error||''));
  return result.stdout;
};
fs.mkdirSync(path.dirname(output),{recursive:true});
run(['sign','--ks',path.join(signing,'vokio.jks'),'--ks-pass','env:VOKIO_SIGNING_PASSWORD','--out',output,input]);
const verification=run(['verify','--verbose','--print-certs',output]);
const expected=fs.readFileSync(path.join(root,'PUBLIC_SIGNING_SHA256.txt'),'utf8').trim();
if(!verification.toLowerCase().includes(expected))throw new Error('The APK signing certificate does not match the public release identity.');
console.log(verification);
console.log(JSON.stringify({apk:output,sha256:createHash('sha256').update(fs.readFileSync(output)).digest('hex')},null,2));
