package com.lazygarden.game

import org.junit.Assert.*
import org.junit.Test

class SceneGroundTest {
 @Test fun allArrivalAndDialogueFeetRemainBelowTheFloorSeam(){
  for(actor in 0..3){
   val y=SceneGround.depth(SceneGround.storyDepth(actor))
   for(step in 0..100){
    val position=CharacterAnimation.move(CharacterAnimation.Position(-.12f,y),CharacterAnimation.Position(.65f,y),step/100f)
    assertTrue(position.y in .80f.. .96f)
    assertEquals(y,position.y,.00001f)
   }
  }
 }
 @Test fun depthClampsAndForegroundActorsAreInFront(){
  assertEquals(.80f,SceneGround.depth(-1f),.00001f)
  assertEquals(.96f,SceneGround.depth(2f),.00001f)
  assertTrue(SceneGround.depth(SceneGround.storyDepth(2))>SceneGround.depth(SceneGround.storyDepth(0)))
 }
 @Test fun fallingAcceleratesAndEndsAtTheSocket(){
  assertEquals(0f,SceneGround.fall(-1f),0f)
  assertEquals(1f,SceneGround.fall(2f),0f)
  assertTrue(SceneGround.fall(.75f)-SceneGround.fall(.5f)>SceneGround.fall(.5f)-SceneGround.fall(.25f))
 }
}
