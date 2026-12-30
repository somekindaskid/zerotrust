package life.zerotrust.dev

import android.os.Bundle
import android.view.WindowManager
import com.journeyapps.barcodescanner.CaptureActivity

/** Camera and decode stay on-device; prevent scan results entering screenshots/recents. */
class PairingScanActivity: CaptureActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        if(getSharedPreferences("appearance",MODE_PRIVATE).getString("hideScreen",null)!="false")window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        super.onCreate(savedInstanceState)
    }
}
