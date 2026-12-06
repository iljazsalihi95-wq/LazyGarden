package com.lazygarden.game

/** Feet remain in the foreground floor band of the original room artwork. */
object SceneGround {
 fun depth(value:Float)=.80f+.16f*value.coerceIn(0f,1f)
 fun storyDepth(index:Int)=if(index<2).35f else .80f
 fun fall(progress:Float):Float {val t=progress.coerceIn(0f,1f);return t*t}
}
