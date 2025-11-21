package com.example.everlite

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.everlite.databinding.FragmentAppGuidanceBinding

class AppGuidanceFragment : Fragment() {

    private var _binding: FragmentAppGuidanceBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAppGuidanceBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Click listeners for each card
        binding.cardNote.setOnClickListener {
            // Navigate to Notes fragment
        }

        binding.cardTask.setOnClickListener {
            // Navigate to Tasks fragment
        }

        binding.cardNotebook.setOnClickListener {
            // Navigate to Notebooks fragment
        }

        binding.cardOrganization.setOnClickListener {
            // Navigate to Organizations fragment
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
