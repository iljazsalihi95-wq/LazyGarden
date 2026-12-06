package com.lazygarden.game

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.MotionEvent
import android.view.animation.LinearInterpolator
import kotlin.math.*

/** Shared rendering machinery; work plans, actors' routes and object transformations differ per scene. */
open class RestorationGardenView(context:Context,private val task:Int,initialElapsed:Long=0,private val checkpoint:(Long)->Unit={},private val onComplete:()->Unit={}):View(context),SceneLifecycle {
 private val plan=RestorationSequence.plan(task)
 private val workTarget=RectF()
 protected val pathWorkPoint=PointF()
 // Reserve the same space throughout the scene so dialogue and the camera stay steady.
 protected val sceneHeight get()=(height-dp(88f).toInt()).coerceAtLeast(1)
 private val toolSlots=Array(3){RectF()}
 private val materialArt=MaterialArt(context)
 private val workshopTools=WorkshopToolArt(context)
 private var selectedTool:Material?=null
 private var wrongToolAt=-3000L
 private var contactX=0f;private var contactY=0f;private var contactAt=-2000L
 init {isClickable=true;contentDescription=plan.title}
 override fun performClick():Boolean {super.performClick();return true}
 override fun onTouchEvent(event:MotionEvent):Boolean {
  if(event.actionMasked==MotionEvent.ACTION_DOWN)return true
  if(event.actionMasked!=MotionEvent.ACTION_UP)return true
  performClick()
  if(paused||completed)return true
  val step=plan.steps[plan.index(ms)]
  val choice=toolSlots.indexOfFirst{it.contains(event.x,event.y)}
  if(choice>=0){selectedTool=RestorationJobs.choices(task,step.key).getOrNull(choice)
   if(selectedTool!=RestorationJobs.tool(task,step.key))wrongToolAt=ms
   invalidate();return true}
  if(event.y>=sceneHeight||!workTarget.contains(event.x,event.y))return true
  if(selectedTool!=null&&selectedTool!=RestorationJobs.tool(task,step.key)){wrongToolAt=ms;invalidate();return true}
  if(step.key in listOf("ARRIVAL","INSPECT","TRY","REVEAL","CELEBRATE"))return true
  contactX=event.x;contactY=event.y;contactAt=ms
  if(save.sfxEnabled)sfx.play(step.sound)
  // Contribute work without skipping the next action or its dialogue.
  val end=plan.steps.take(plan.index(ms)+1).sumOf{it.duration}
  ms=(ms+180).coerceAtMost(end-1)
  checkpoint(ms);invalidate();return true
 }
 private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
 private val art=GameSkin.bitmap(context,R.drawable.restoration_objects)
 private val props=GameSkin.bitmap(context,R.drawable.garden_work_props)
 private val actorPlayers=mutableMapOf<String,CharacterAnimation.Player>()
 private val backdrop=GardenBackdrop(context,task)
 private val background=GameSkin.bitmap(context,R.drawable.garden_before)
 private val after=GameSkin.bitmap(context,R.drawable.garden_estate)
 private val save=GardenSave(context)
 private val voice=GardenVoice(context){save.voiceEnabled}
 private val sfx=GardenSfx(context)
 private var ms=initialElapsed.coerceIn(0,plan.duration);private var clock:ValueAnimator?=null
 private var completed=false;private var paused=false;private var lastStep=-1;private var lastFoley=0L
 internal val sceneElapsedMillis get()=ms
 override fun onAttachedToWindow(){super.onAttachedToWindow();resumeScene()}
 internal fun dispose(){pauseScene();voice.release();sfx.release()}
 override fun onDetachedFromWindow(){dispose();super.onDetachedFromWindow()}
 override fun onWindowVisibilityChanged(v:Int){super.onWindowVisibilityChanged(v);if(v==VISIBLE&&!paused)startClock() else stopClock()}
 override fun pauseScene(){paused=true;stopClock()}
 override fun resumeScene(){paused=false;startClock()}
 private fun stopClock(){checkpoint(ms);voice.stop();sfx.pause();clock?.removeAllUpdateListeners();clock?.cancel();clock=null}
 private fun startClock(){if(clock!=null||!isAttachedToWindow||windowVisibility!=VISIBLE||paused||completed)return
  var last=android.os.SystemClock.uptimeMillis();clock=ValueAnimator.ofFloat(0f,1f).apply{duration=12000;repeatCount=ValueAnimator.INFINITE;interpolator=LinearInterpolator();addUpdateListener{
   val now=android.os.SystemClock.uptimeMillis()
   val current=plan.steps[plan.index(ms)]
   if(selectedTool==null||selectedTool==RestorationJobs.tool(task,current.key))ms=(ms+(now-last).coerceIn(0,500)).coerceAtMost(plan.duration)
   last=now
   val i=plan.index(ms);val step=plan.steps[i]
   if(i!=lastStep){lastStep=i;selectedTool=null
    if(step.line.isNotBlank())voice.speakLine("restoration_$task",step.key.lowercase(),if(step.speaker==1)RestorationJobs.worker(task,step.key).id else listOf("lazi","greku","meli","rona")[step.speaker],save.language,SceneText.line(step.line,save.language),step.duration);if(save.sfxEnabled)sfx.play(step.sound)}
   if(ms-lastFoley>1100&&step.sound.isNotBlank()){lastFoley=ms;if(save.sfxEnabled&&step.key !in listOf("CELEBRATE","REVEAL","LIGHT"))sfx.play(step.sound)}
   if(ms>=plan.duration&&!completed){completed=true;checkpoint(ms);post{if(isAttachedToWindow)onComplete()}}
   invalidate()
  };start()}
 }
 override fun onDraw(c:Canvas){super.onDraw(c);val scene=c.save();c.clipRect(0,0,width,sceneHeight);val scale=max(width.toFloat()/background.width,sceneHeight.toFloat()/background.height);val w=background.width*scale;val h=background.height*scale
  val camera=(ms/4000f).coerceIn(0f,1f)*(1-((ms-plan.duration+3000)/3000f).coerceIn(0f,1f));val maxZoom=when(task){3->2f;4->1.5f;5->1.35f;6->1.15f;else->1.25f};val zoom=1+camera*(maxZoom-1);val d=RectF((width-w*zoom)/2,(sceneHeight-h*zoom)/2,(width+w*zoom)/2,(sceneHeight+h*zoom)/2)
  val anchor=WorldRestorationArt.objectRect(d,task);d.offset((width*.5f-anchor.centerX())*camera,(sceneHeight*.64f-anchor.bottom)*camera)
  d.offset(d.left.coerceIn((width-d.width()).coerceAtMost(0f),0f)-d.left,d.top.coerceIn((sceneHeight-d.height()).coerceAtMost(0f),0f)-d.top)
  if(task==2)pathWorkPoint.set(d.left+d.width()*EstatePathPlan.workX,d.top+d.height()*EstatePathPlan.workY)
  val step=plan.steps[plan.index(ms)]
  if(task==WindowWorkshop.TASK){
   val room=WindowWorkshop.frame(context,width.toFloat(),sceneHeight.toFloat())
   WindowWorkshop.drawRoom(context,c,p,room,plan.progress(ms,"REMOVE"),plan.progress(ms,"WINDOWS"))
   workTarget.set(WindowWorkshop.pane(room))
   workTarget.inset(-dp(12f),-dp(12f))
   val work=step.key in windowWorkSteps
   windowActors(c,room,step,work)
   drawContact(c)
   drawDialogue(c,step)
   c.restoreToCount(scene)
   drawWorkTools(c,step,work)
   return
  }
  backdrop.draw(c,d);WorldRestorationArt.water(c,p,d,ms.toFloat())
  WorldRestorationArt.draw(context,c,d,task,ms/12000f)
  val f=plan.fraction(ms)
  if(task>=7){
   val repairKeys=listOf("REPAIR","WINDOWS","ROOF","ASSEMBLE","LIGHT")
   val repair=repairKeys.maxOf{plan.progress(ms,it)}
   val final=plan.progress(ms,"REVEAL")
   EstateRoomArt.draw(context,c,p,RectF(0f,0f,width.toFloat(),sceneHeight.toFloat()),task,repair,final,ms)
  }else if(task==2){WorldRestorationArt.path(context,c,p,d,plan.progress(ms,"REMOVE"),plan.progress(ms,"PLACE"));tool(c,d,8,.73f,.83f,.18f)}else{
   val row=task-3;val r=WorldRestorationArt.objectRect(d,task)
   if(task==3&&plan.progress(ms,"REMOVE")>0){val clean=c.save();c.clipRect(d.left,d.top+d.height()*.44f,d.left+d.width()*.34f,d.top+d.height()*.68f);p.alpha=(255*plan.progress(ms,"REMOVE")).toInt();c.drawBitmap(after,null,d,p);p.alpha=255;c.restoreToCount(clean)}
   val repaired=if(task==4)plan.progress(ms,"PLANT") else plan.progress(ms,"REPAIR")
   val finished=when(task){3->.6f*plan.progress(ms,"PAINT")+.3f*plan.progress(ms,"ASSEMBLE")+.1f*plan.progress(ms,"CLEAN");5->.65f*plan.progress(ms,"PAINT")+.2f*plan.progress(ms,"DECORATE")+.15f*plan.progress(ms,"LIGHT");6->.55f*plan.progress(ms,"PAINT")+.2f*plan.progress(ms,"WINDOWS")+.15f*plan.progress(ms,"DECORATE")+.1f*plan.progress(ms,"LIGHT");else->plan.progress(ms,"GROW")}
   if(task==6){
    // Restore the actual manor in the estate illustration; avoid placing a second toy house in front of it.
    val roof=RectF(d.left+d.width()*.30f,d.top,d.right,d.top+d.height()*.20f)
    val roofLayer=c.save();c.clipRect(roof.left,roof.top,roof.left+roof.width()*plan.progress(ms,"ROOF"),roof.bottom);c.drawBitmap(after,null,d,p);c.restoreToCount(roofLayer)
    val house=RectF(d.left+d.width()*.30f,d.top,d.right,d.top+d.height()*.43f)
    val s=c.save();c.clipRect(house.left,house.top,house.left+house.width()*finished,house.bottom);c.drawBitmap(after,null,d,p);c.restoreToCount(s)
   }else{RestorationObjectArt.draw(c,p,art,row*3,r);reveal(c,r,repaired){RestorationObjectArt.draw(c,p,art,row*3+1,r)};reveal(c,r,finished){RestorationObjectArt.draw(c,p,art,row*3+2,r)}}
   if(task==6&&step.key !in listOf("ARRIVAL","INSPECT","CELEBRATE"))SpriteArt.draw(c,p,props,4,3,10,RectF(d.left+d.width()*.28f,d.top+d.height()*.14f,d.left+d.width()*.43f,d.top+d.height()*.60f),(255*(1-plan.progress(ms,"REVEAL"))).toInt())
   if(task==5&&step.key in listOf("LIGHT","REVEAL","CELEBRATE")){p.shader=RadialGradient(r.centerX(),r.top+r.height()*.25f,r.width()*.45f,intArrayOf(0x55ffe9a0,0x00ffe9a0),null,Shader.TileMode.CLAMP);c.drawOval(r,p);p.shader=null}
  }
  workTarget.set(if(task>=7)RectF(width*.28f,sceneHeight*.35f,width*.76f,sceneHeight*.75f) else WorldRestorationArt.objectRect(d,task));workTarget.inset(-dp(24f),-dp(24f))
  val work=step.key !in listOf("ARRIVAL","INSPECT","TRY","REVEAL","CELEBRATE")

  if(step.key in listOf("WATER","GROW")){tool(c,d,6,.69f,.65f,.16f);for(i in 0..15){val t=((ms%1100)/1100f+i*.07f)%1f;p.color=0xbb9ce9ff.toInt();c.drawCircle(width*(.59f-t*.22f),sceneHeight*(.53f+t*.19f),d.width()*.0025f,p)}}
  actors(c,d,if(task>=7)workTarget else WorldRestorationArt.objectRect(d,task),step,work)
  if(work)particles(c,d,step.sound,f)
  drawContact(c)
  if(step.key=="CELEBRATE"){for(i in 0..27){val t=((ms%2300)/2300f+i*.037f)%1f;p.color=if(i%2==0)0xffffd86b.toInt() else 0xffb1efc6.toInt();p.alpha=((1-t)*210).toInt();c.drawCircle(width*(i*0.173f%1),sceneHeight*(.25f+t*.60f),dp(2f),p)};p.alpha=255}
  drawDialogue(c,step)
  c.restoreToCount(scene)
  drawWorkTools(c,step,work)
 }
 private val windowWorkSteps=setOf("REMOVE","WINDOWS","REPAIR","CLEAN")
 private fun windowActors(c:Canvas,room:RectF,step:RestorationSequence.Step,work:Boolean){
  val ids=listOf("lazi","besi","meli","rona")
  val arrival=plan.progress(ms,"ARRIVAL")
  val progress=CharacterAnimation.ease(plan.fraction(ms))
  val contact=WindowWorkshop.contact(room,step.key,progress)
  for(index in listOf(1,0,2,3)){
   val id=ids[index]
   val actor=SceneCast.actor(id)
   val route=WindowWorkshop.position(room,index,arrival,true)
   val state=when{
    arrival<1f->CharacterAnimation.State.WALK
    index==1&&work->CharacterAnimation.State.WORK
    index==step.speaker&&voice.isTalking->CharacterAnimation.State.TALK
    else->CharacterAnimation.State.IDLE
   }
   val player=actorPlayers.getOrPut(id){CharacterAnimation.Player()}
   player.update(state,ms)
   val actorHeight=WindowWorkshop.actorHeight(room,actor.child,index!=1)
   val right=if(arrival<1f)route.facingRight else route.position.x<room.centerX()
   val installerPose=if(index!=1||arrival<1f)null else if(!work)0 else {
    if((kotlin.math.sin(progress*12f)>.10f))3 else 2
   }
   WindowWorkshop.drawActor(context,c,p,id,player,ms,route.position,actorHeight,right,installerPose,
    WindowWorkshop.walkDistance(room,route.position,route.facingRight))
   if(index==1&&work){
    val hand=PointF(route.position.x + actorHeight*(if(installerPose==3).30f else .22f),
     route.position.y-actorHeight*(if(installerPose==3).85f else .77f))
    WindowWorkshop.drawTool(workshopTools,c,p,WorkshopTool.forWindowStep(step.key),hand,contact)
   }
  }
 }
 private fun drawDialogue(c:Canvas,step:RestorationSequence.Step){
  if(step.line.isNotBlank())SceneBubble.draw(c,p,width,sceneHeight,if(step.speaker==1)RestorationJobs.worker(task,step.key).name else listOf("Lazi","Greku","Meli","Rona").getOrElse(step.speaker){"Lazi"},SceneText.line(step.line,save.language),dp(1f),width*(if(step.speaker%2==0).26f else .74f))
 }
 private fun drawContact(c:Canvas){
  val contact=(ms-contactAt)/650f
  if(contact in 0f..1f){
   p.style=Paint.Style.STROKE;p.strokeWidth=dp(2f);p.color=0xffffd47a.toInt();p.alpha=((1-contact)*230).toInt()
   c.drawCircle(contactX,contactY,dp(8f)+contact*dp(32f),p);p.style=Paint.Style.FILL
   for(i in 0..9){val angle=i*PI.toFloat()/5;val radius=contact*dp(42f);c.drawCircle(contactX+cos(angle)*radius,contactY+sin(angle)*radius-contact*dp(18f),dp(3f)*(1-contact),p)}
   p.alpha=255
  }
 }
 private fun drawWorkTools(c:Canvas,step:RestorationSequence.Step,work:Boolean){
  toolSlots.forEach{it.setEmpty()}
  val cx=width*.5f
  p.shader=null;p.style=Paint.Style.FILL;p.color=0xff1b3b37.toInt()
  c.drawRect(0f,sceneHeight.toFloat(),width.toFloat(),height.toFloat(),p)
  val bar=RectF(width*.14f,height-dp(11f),width*.86f,height-dp(7f))
  p.color=0xff44675e.toInt()
  c.drawRoundRect(bar,dp(2f),dp(2f),p)
  p.color=0xffa8df61.toInt()
  c.drawRoundRect(bar.left,bar.top,bar.left+bar.width()*ms/plan.duration,bar.bottom,dp(2f),dp(2f),p)
  if(!work)return

  val choices=RestorationJobs.choices(task,step.key)
  val gap=dp(10f)
  val size=min(dp(48f),(width-dp(32f)-2*gap)/3f)
  val y=sceneHeight+dp(23f)
  p.color=0xffffe3a7.toInt();p.textSize=dp(12f);p.textAlign=Paint.Align.CENTER;p.typeface=Typeface.DEFAULT_BOLD
  val title=RestorationJobs.title(task,step.key,save.language)
  val titleWidth=(width-dp(24f)).coerceAtLeast(1f)
  p.textSize*=min(1f,titleWidth/p.measureText(title))
  c.drawText(title,cx,sceneHeight+dp(16f),p)
  choices.forEachIndexed{i,m->val x=cx+(i-1)*(size+gap);val r=toolSlots[i];r.set(x-size/2,y,x+size/2,y+size)
   p.color=if((selectedTool?:RestorationJobs.tool(task,step.key))==m)0xffd9bd72.toInt() else 0xff698d81.toInt()
   c.drawRoundRect(r,dp(10f),dp(10f),p);val inner=RectF(r);inner.inset(dp(7f),dp(7f));if(task==WindowWorkshop.TASK&&m==RestorationJobs.tool(task,step.key)){
    workshopTools.draw(c,p,WorkshopTool.forWindowStep(step.key),inner)
   }else materialArt.draw(c,p,m,inner,task)
  }
 }
 private inline fun reveal(c:Canvas,r:RectF,f:Float,draw:()->Unit){if(f<=0)return;val s=c.save();c.clipRect(r.left,r.top,r.left+r.width()*f,r.bottom);draw();c.restoreToCount(s)}
 private fun tool(c:Canvas,d:RectF,i:Int,x:Float,y:Float,w:Float){val cx=width*x;val bottom=sceneHeight*y;val ww=width*w;SpriteArt.draw(c,p,props,4,3,i,RectF(cx-ww/2,bottom-ww*.65f,cx+ww/2,bottom))}
 private fun particles(c:Canvas,d:RectF,sound:String,f:Float){for(i in 0..11){val t=((ms%1200)/1200f+i*.083f)%1f;p.color=if(sound=="water")0xff8cdeff.toInt() else 0xffd7bd87.toInt();p.alpha=((1-t)*150).toInt();c.drawCircle((if(task==2)pathWorkPoint.x else workTarget.centerX())+sin(i*4f)*workTarget.width()*.12f*t,(if(task==2)pathWorkPoint.y else workTarget.centerY())-sceneHeight*.06f*t,d.width()*.004f*(1-t),p)};p.alpha=255}
 private fun actors(c:Canvas,d:RectF,target:RectF,step:RestorationSequence.Step,work:Boolean){
  val arrival=plan.progress(ms,"ARRIVAL")
  val drawOrder=if(task==2)(0..4).sortedBy{EstatePathPlan.crewPosition(it,arrival).y} else if(task>=7)(0..3).sortedBy{SceneGround.storyDepth(it)} else (0..3).toList()
  for(id in drawOrder){
   val actorId=SceneCast.canonical(if(id==1)RestorationJobs.worker(task,step.key).id else listOf("lazi","lazi","meli","rona","cufi")[id])
   val actor=SceneCast.actor(actorId)
   val arrive=CharacterAnimation.ease(arrival);val offsets=floatArrayOf(-.57f,.57f,-.84f,.84f,0f);val tx=if(task>=7)width*floatArrayOf(.28f,.65f,.12f,.86f)[id] else if(task==6)width*floatArrayOf(.16f,.40f,.60f,.84f)[id] else (if(id==1)target.right+width*.025f else target.centerX()+offsets[id]*target.width()).coerceIn(width*.13f,width*.87f)
   val ground=if(task>=7)EstateRoomArt.floorY(RectF(0f,0f,width.toFloat(),sceneHeight.toFloat()),SceneGround.storyDepth(id)) else if(task==6)sceneHeight*.88f else target.bottom+sceneHeight*(if(id==1).035f else if(id==0).10f else .19f)
   val changedAt=if(id==1)RestorationJobs.arrivalAt(plan,plan.index(ms)) else 0L
   val crewProgress=if(id==1&&changedAt>0L)WorkApproach.progress(ms-changedAt) else arrival
   val scaffold=if(task==6&&id==1)plan.progress(ms,"SCAFFOLD")*(1-plan.progress(ms,"REVEAL")) else 0f
   val station=WorkApproach.platformStation(
    CharacterAnimation.Position(tx/width,(if(task>=7)ground else ground.coerceAtMost(sceneHeight*.88f))/sceneHeight),
    CharacterAnimation.Position((d.left+d.width()*.34f)/width,(d.top+d.height()*.56f)/sceneHeight),scaffold)
   val route=if(task>=7)CharacterAnimation.move(CharacterAnimation.Position(if(id%2==0)-.12f else 1.12f,station.y),station,crewProgress) else WorkApproach.position(station.x,station.y,crewProgress,id%2!=0)
   var x=route.x*width;var y=route.y*sceneHeight
   if(task==2){
    val station=EstatePathPlan.crewPosition(id,arrival)
    x=d.left+d.width()*station.x
    y=d.top+d.height()*station.y
   }

   val state=when{crewProgress<1f||scaffold in .001f.. .999f->ResidentAnimation.State.WALK;step.key=="CELEBRATE"->ResidentAnimation.State.CELEBRATE;work&&(id==1||id==0&&step.key in listOf("CLEAR","CLEAN","REMOVE","ASSEMBLE"))->ResidentAnimation.State.WORK;step.speaker==id->ResidentAnimation.State.TALK;step.key=="REVEAL"->ResidentAnimation.State.HAPPY;else->ResidentAnimation.State.LOOK}
   p.shader=null;p.alpha=255;p.color=0x44302010
   c.drawOval(RectF(x-width*.065f,y-width*.012f,x+width*.065f,y+width*.012f),p)
   val mood=when{
    ms-wrongToolAt in 0..1400->ActorGesture.Mood.SAD
    step.key=="INSPECT"->if(id==1)ActorGesture.Mood.ANALYSE else ActorGesture.Mood.SURPRISE
    step.key=="CELEBRATE"||step.key=="REVEAL"->ActorGesture.Mood.JOY
    state==ResidentAnimation.State.WORK->ActorGesture.Mood.WORK
    else->ActorGesture.Mood.THINK
   }
   val liveState=when(state){
    ResidentAnimation.State.WALK->CharacterAnimation.State.WALK
    ResidentAnimation.State.WORK->CharacterAnimation.State.WORK
    ResidentAnimation.State.TALK->if(voice.isTalking)CharacterAnimation.State.TALK else CharacterAnimation.State.IDLE
    ResidentAnimation.State.CELEBRATE,ResidentAnimation.State.HAPPY->CharacterAnimation.State.HAPPY
    ResidentAnimation.State.LOOK->CharacterAnimation.State.THINK
    else->CharacterAnimation.State.IDLE
   }
   val player=actorPlayers.getOrPut(actorId){CharacterAnimation.Player()};player.update(liveState,ms)
   val w=width*(if(actor.child).17f else .23f);val ah=w*CharacterSprites.aspect(context,actor.sprite)
   val right=x<target.centerX()
   SceneActorArt.draw(context,c,p,actorId,player,ms+id*130L,RectF(x-w/2,y-ah,x+w/2,y),right)
   if(id in 0..1&&state==ResidentAnimation.State.WORK){
    val hx=x+if(x<target.centerX())w*.28f else -w*.28f;val hy=y-w*.55f
    val held=c.save();c.rotate(sin(ms/230f+id*.8f)*14f,hx,hy)
    materialArt.draw(c,p,if(id==0)Material.TOOL else selectedTool?:RestorationJobs.tool(task,step.key),RectF(hx-w*.16f,hy-w*.20f,hx+w*.16f,hy+w*.12f));c.restoreToCount(held)
   }
   if(step.key in listOf("INSPECT","CELEBRATE","REVEAL")||ms-wrongToolAt in 0..1400)ActorGesture.draw(c,p,mood,x,y-w*1.38f,w,ms)
   if(id==1){p.color=0xffffe3a7.toInt();p.textSize=dp(11f);p.textAlign=Paint.Align.CENTER;p.typeface=Typeface.DEFAULT_BOLD
    c.drawText(RestorationJobs.worker(task,step.key).name,x,y+dp(16f),p)}
  }}
 private fun dp(v:Float)=v*resources.displayMetrics.density
}
object SceneBubble {
 fun draw(c:Canvas,p:Paint,w:Int,h:Int,name:String,line:String,d:Float,tailX:Float=w*.5f){
  val left=18*d;val right=w-18*d;p.typeface=Typeface.DEFAULT;p.textSize=13*d;val lines=mutableListOf<String>();var row=""
  for(word in line.split(' ')){if(row.isNotBlank()&&p.measureText("$row $word")>right-left-28*d){lines.add(row);row=word}else row=if(row.isBlank())word else "$row $word"};if(row.isNotBlank())lines.add(row)
  val r=RectF(left,h*.19f,right,h*.19f+(60+(lines.size-1).coerceAtLeast(0)*17)*d);p.color=0xf9fff7df.toInt();p.style=Paint.Style.FILL;c.drawRoundRect(r,18*d,18*d,p)
  val tx=tailX.coerceIn(r.left+24*d,r.right-24*d);c.drawPath(Path().apply{moveTo(tx-8*d,r.bottom-d);lineTo(tx+8*d,r.bottom-d);lineTo(tx+5*d,r.bottom+12*d);close()},p)
  p.textAlign=Paint.Align.LEFT;p.typeface=Typeface.DEFAULT_BOLD;p.textSize=14*d;p.color=0xff26724a.toInt();c.drawText(name,r.left+14*d,r.top+23*d,p)
  p.typeface=Typeface.DEFAULT;p.textSize=13*d;p.color=0xff543b25.toInt();lines.forEachIndexed{i,text->c.drawText(text,r.left+14*d,r.top+(46+i*17)*d,p)}
 }
}
