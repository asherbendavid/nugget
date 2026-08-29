package cvc.dashingdog.nugget.ui

import android.app.TimePickerDialog
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TimePicker
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import cvc.dashingdog.nugget.R
import cvc.dashingdog.nugget.databinding.FragmentSettingsBinding

/**
 * Bottom sheet for configuring the daily reminder time. Uses the native
 * TimePicker widget in spinner mode.
 *
 * Reads the current reminder time (minutes-since-midnight) from arguments
 * and reports the user's choice back via [onTimeSelected] — this fragment
 * does not touch DataStore or NuggetRepository directly; the caller
 * (MainActivity, via the ViewModel) is responsible for persisting the
 * result. This keeps the fragment itself trivially JVM-testable if needed
 * later, and matches the project's convention of keeping DataStore writes
 * out of UI-layer classes.
 */
class SettingsBottomSheetFragment : BottomSheetDialogFragment() {

    /** Set by the host (MainActivity) before showing the fragment. */
    var onTimeSelected: ((minutesSinceMidnight: Int) -> Unit)? = null

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    companion object {
        private const val ARG_INITIAL_MINUTES = "initial_minutes"

        fun newInstance(currentMinutesSinceMidnight: Int): SettingsBottomSheetFragment {
            return SettingsBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_INITIAL_MINUTES, currentMinutesSinceMidnight)
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val initialMinutes = arguments?.getInt(ARG_INITIAL_MINUTES) ?: 480
        setPickerTime(binding.reminderTimePicker, initialMinutes / 60, initialMinutes % 60)

        binding.settingsCancelButton.setOnClickListener { dismiss() }

        binding.settingsDoneButton.setOnClickListener {
            val hour = getPickerHour(binding.reminderTimePicker)
            val minute = getPickerMinute(binding.reminderTimePicker)
            onTimeSelected?.invoke(hour * 60 + minute)
            dismiss()
        }
    }

    // TimePicker's hour/minute accessors changed at API 23; minSdk is 29
    // so the modern API is always available, but kept as small helpers for
    // clarity and in case minSdk ever changes.
    private fun setPickerTime(picker: TimePicker, hour: Int, minute: Int) {
        picker.hour = hour
        picker.minute = minute
    }

    private fun getPickerHour(picker: TimePicker): Int = picker.hour
    private fun getPickerMinute(picker: TimePicker): Int = picker.minute

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}