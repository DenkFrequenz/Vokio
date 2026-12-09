package de.sascha.voice;
public final class GlideGateChecks {
 private static int checks;static void yes(boolean b,String message){checks++;if(!b)throw new AssertionError(message);}
 public static void main(String[] args){
  GlideCommitGate gate=new GlideCommitGate();long hidden=gate.token();yes(!gate.accepts(hidden),"hidden editor cannot receive glide");
  gate.show();long gesture=gate.token();yes(gate.accepts(gesture),"visible unchanged editor accepts result");
  yes(gate.accepts(gesture),"expected sequential keyboard commits do not invalidate pending gestures");
  gate.invalidate();yes(!gate.accepts(gesture),"manual key or unexpected selection invalidates pending result");
  long moved=gate.token();yes(gate.accepts(moved),"fresh gesture after cursor change");
  gate.hide();yes(!gate.accepts(moved),"hidden keyboard rejects delayed completion");gate.show();yes(!gate.accepts(moved),"reopened keyboard does not revive old completion");
  long next=gate.token();gate.invalidate();yes(!gate.accepts(next),"editor switch invalidates");
  DotGesture hold=new DotGesture();hold.down(0,0,0,true);yes(hold.hold()==DotGesture.Action.START_HOLD&&hold.holding(),"hold active while asynchronous preparation starts");yes(hold.up(700)==DotGesture.Action.STOP_HOLD&&!hold.holding(),"release clears hold before async start callback");
  hold.down(0,0,0,true);hold.hold();yes(hold.cancel()==DotGesture.Action.CANCEL_HOLD&&!hold.holding(),"cancel clears hold ownership");
  System.out.println(checks+" glide/hold ownership checks PASS; no Android execution");
 }
}
