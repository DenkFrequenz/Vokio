import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {spawnSync} from 'node:child_process';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const output=path.join(root,'outputs','host');fs.mkdirSync(path.join(output,'classes'),{recursive:true});fs.mkdirSync(path.join(output,'data'),{recursive:true});
const ext=process.platform==='win32'?'.exe':'';
const java=process.env.JAVA_HOME?path.join(process.env.JAVA_HOME,'bin','java'+ext):'java';
const javac=process.env.JAVA_HOME?path.join(process.env.JAVA_HOME,'bin','javac'+ext):'javac';
const names=['ContextualCorrectionChecks','RecorderResponsivenessChecks','DiagnosticsChecks','ProgressiveInsertionChecks','FinalCommitChecks','DictationInsertionChecks','FormattingDeadlineChecks','DeepgramRealtimeChecks','SinglePassDictationChecks','NameLookupChecks','NamePipelineChecks','ProviderFallbackChecks','SpokenNumberChecks','EmojiMatchChecks','TextShortcutChecks','RealtimeChecks','StreamingChecks','BackgroundStructureChecks','RecoveryCancelChecks','RecoveryChecks','HistoryChecks','StartChecks','ImeTargetChecks','ProviderSetupChecks','ModelCatalogChecks','AutomaticProviderChecks','KeyboardChecks','TranslationChecks','DictationTranslationChecks','PredictiveChecks','PersonalPredictionChecks','TypingQualityChecks','TypingLatencyChecks','TypingPreservationChecks','TypingEverydayChecks','TypingFastChecks','GlideGateChecks'];
names.push('PhrasePredictionChecks');
const run=(exe,args,timeout=60000)=>spawnSync(exe,args,{cwd:root,encoding:'utf8',timeout,windowsHide:true,maxBuffer:4*1024*1024});
const compile=run(javac,['--release','8','-encoding','UTF-8','-classpath',path.join(process.env.ANDROID_HOME,'platforms','android-36','android.jar'),'-sourcepath',path.join(root,'src/java'),'-d',path.join(output,'classes'),...names.map(n=>path.join(root,'src/test/de/sascha/voice',n+'.java'))]);
fs.writeFileSync(path.join(output,'compile.log'),(compile.stdout||'')+(compile.stderr||''));
if(compile.status!==0){console.log(compile.stderr||compile.error);process.exit(1);}
const results={};
for(const name of (process.argv.length>2?names.filter(n=>process.argv.slice(2).includes(n)):names)){
 const usesAssets=/EmojiMatch|PredictiveChecks|PhrasePredictionChecks|Typing/.test(name);
 const dataRoot=fs.realpathSync(path.join(output,'data'));
 const data=usesAssets?path.join(root,'keyboard/app/src/main/assets/sparky/nlp'):fs.mkdtempSync(path.join(dataRoot,name+'-'));
 const result=run(java,['-cp',path.join(output,'classes'),'de.sascha.voice.'+name,data]);
 const log=(result.stdout||'')+(result.stderr||'');fs.writeFileSync(path.join(output,name+'.log'),log);
 results[name]={exit:result.status,summary:log.trim()};console.log(name+': '+(result.status===0?'PASS':'FAIL\n'+log));
 if(!usesAssets&&result.status===0){
   const resolved=fs.realpathSync(data);
   if(path.dirname(resolved)!==dataRoot)throw new Error('Unexpected temporary test directory.');
   fs.rmSync(resolved,{recursive:true,force:true});
 }
}
fs.writeFileSync(path.join(output,process.argv.length>2?'targeted-result.json':'result.json'),JSON.stringify(results,null,2));
process.exit(Object.values(results).every(r=>r.exit===0)?0:1);
